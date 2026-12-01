package dev.devdeck.macro;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static dev.devdeck.macro.MacroModel.*;

@Service
class ManagedProcesses {
    record Definition(String id, String name, String executable, List<String> arguments, String directory,
                      Map<String, String> environment, URI health, String shutdownLine, boolean exposeOutput) {
        void validate() {
            requireId(id);
            if (name == null || name.isBlank() || name.length() > 80 || !localAbsolute(executable)
                    || !localAbsolute(directory) || !executable.toLowerCase(Locale.ROOT).endsWith(".exe"))
                throw invalid("Invalid process definition");
            if (arguments != null && (arguments.size() > 64 || arguments.stream().anyMatch(s -> !safe(s, 2048))))
                throw invalid("Invalid process arguments");
            if (environment != null && (environment.size() > 64 || environment.entrySet().stream().anyMatch(
                    e -> !e.getKey().matches("[A-Za-z_][A-Za-z0-9_]*") || !safe(e.getValue(), 4096))))
                throw invalid("Invalid process environment");
            if (shutdownLine != null && (!safe(shutdownLine, 256) || shutdownLine.contains("\r") || shutdownLine.contains("\n")))
                throw invalid("Invalid shutdown line");
            if (health != null && (!Set.of("http", "https").contains(Objects.toString(health.getScheme(), ""))
                    || !"127.0.0.1".equals(health.getHost()) || health.getPort() < 1 || health.getPort() > 65535
                    || health.getUserInfo() != null || health.getFragment() != null))
                throw invalid("Health endpoint must use explicit IPv4 loopback and port");
        }

        private static boolean localAbsolute(String path) {
            return safe(path, 512) && !path.startsWith("\\") && !path.startsWith("/") && Path.of(path).isAbsolute();
        }

        private static boolean safe(String value, int limit) {
            return value != null && value.length() <= limit && value.indexOf(0) < 0;
        }
    }

    record Catalog(List<Definition> processes) {}
    record View(String id, String name, String state, boolean healthConfigured, String health, String output) {}
    private static final class Running {
        final Process process;
        final Instant started;
        final StringBuilder output = new StringBuilder();

        Running(Process process) {
            this.process = process;
            this.started = process.info().startInstant().orElse(null);
        }

        boolean matches() {
            return process.isAlive() && started != null && process.info().startInstant().filter(started::equals).isPresent();
        }

        synchronized void append(String text) {
            output.append(text);
            if (output.length() > 8192) output.delete(0, output.length() - 8192);
        }

        synchronized String tail() { return output.toString(); }
    }

    private final Map<String, Definition> definitions = new LinkedHashMap<>();
    private final Map<String, Running> running = new ConcurrentHashMap<>();
    private final Map<String, String> health = new ConcurrentHashMap<>();
    private final Set<String> previous;
    private final MacroFiles files;
    private final Path ownership;

    record Ownership(Set<String> ids) {}

    ManagedProcesses(MacroFiles files, @Value("${devdeck.processes-file}") String path,
                     @Value("${devdeck.process-ownership-file}") String ownership) {
        this.files = files;
        this.ownership = Path.of(ownership);
        previous = new HashSet<>(files.read(this.ownership, Ownership.class, new Ownership(Set.of())).ids());
        var catalog = files.read(Path.of(path), Catalog.class, new Catalog(List.of()));
        if (catalog.processes().size() > 16) throw new IllegalStateException("Too many managed process definitions");
        for (var definition : catalog.processes()) {
            definition.validate();
            if (definitions.putIfAbsent(definition.id(), definition) != null)
                throw new IllegalStateException("Duplicate managed process ID");
        }
    }

    synchronized List<View> list() {
        return definitions.values().stream().map(d -> {
            var active = running.get(d.id());
            String state = active != null ? (active.process.isAlive() ? "RUNNING" : "EXITED")
                    : previous.contains(d.id()) ? "UNKNOWN" : "NOT_STARTED";
            return new View(d.id(), d.name(), state, d.health() != null,
                    health.getOrDefault(d.id(), "NOT_CHECKED"), d.exposeOutput() && active != null ? active.tail() : null);
        }).toList();
    }

    synchronized String start(String id) throws IOException {
        var d = definition(id);
        var active = running.get(id);
        if (active != null && active.process.isAlive()) return "Already running";
        if (active == null && previous.contains(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Previous process ownership is unknown after restart");
        var directory = Path.of(d.directory()).toRealPath();
        var executable = Path.of(d.executable()).toRealPath();
        if (!Definition.localAbsolute(directory.toString()) || !Definition.localAbsolute(executable.toString())
                || !Files.isDirectory(directory) || !Files.isRegularFile(executable))
            throw invalid("Configured process files are unavailable");
        var command = new ArrayList<String>();
        command.add(executable.toString());
        if (d.arguments() != null) command.addAll(d.arguments());
        var builder = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true);
        var environment = builder.environment();
        environment.keySet().removeIf(key -> !Set.of("systemroot", "windir", "path", "temp", "tmp",
                "userprofile", "localappdata", "appdata", "programdata").contains(key.toLowerCase(Locale.ROOT)));
        if (d.environment() != null) environment.putAll(d.environment());
        // Persist the intent before dispatch so a crash cannot cause an automatic duplicate launch.
        var next = new HashSet<>(previous);
        next.add(id);
        files.write(ownership, new Ownership(next));
        previous.add(id);
        var child = new Running(builder.start());
        running.put(id, child);
        health.remove(id);
        child.process.onExit().thenRun(() -> forgetExited(id, child));
        Thread.startVirtualThread(() -> capture(child));
        return "Process started";
    }

    private synchronized void forgetExited(String id, Running child) {
        if (running.get(id) != child || child.process.isAlive()) return;
        var next = new HashSet<>(previous);
        next.remove(id);
        files.write(ownership, new Ownership(next));
        previous.remove(id);
        health.remove(id);
    }

    synchronized String stop(String id) throws IOException, InterruptedException {
        var d = definition(id);
        var child = running.get(id);
        if (child == null || !child.matches())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No verified running process owned by this backend");
        if (d.shutdownLine() != null) {
            var stdin = child.process.getOutputStream();
            stdin.write((d.shutdownLine() + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
            stdin.flush();
        } else if (child.process.supportsNormalTermination()) {
            child.process.destroy();
        } else {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Configure a supported graceful shutdown line");
        }
        if (!child.process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS))
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "Process has not confirmed exit");
        return "Process exited";
    }

    String checkHealth(String id) throws IOException {
        var uri = definition(id).health();
        if (uri == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "No configured health endpoint");
        var connection = (HttpURLConnection) uri.toURL().openConnection(Proxy.NO_PROXY);
        connection.setConnectTimeout(1200);
        connection.setReadTimeout(1500);
        connection.setInstanceFollowRedirects(false);
        health.put(id, "UNHEALTHY");
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("Health check did not report success");
            health.put(id, "HEALTHY");
            return "Health check passed";
        } finally {
            connection.disconnect();
        }
    }

    private Definition definition(String id) {
        var entry = definitions.get(id);
        if (entry == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Managed process is not approved");
        return entry;
    }

    private static void capture(Running child) {
        try (var reader = child.process.inputReader(StandardCharsets.UTF_8)) {
            char[] buffer = new char[1024];
            for (int count; (count = reader.read(buffer)) != -1; ) child.append(new String(buffer, 0, count));
        } catch (IOException ignored) {}
    }
}
