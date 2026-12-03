package dev.devdeck.apps;

import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Repository
class AppRegistry {
    private volatile Map<String, RegisteredApp> entries;
    private final ObjectMapper mapper;
    private final Path path;
    private String revision;
    AppRegistry(ObjectMapper mapper, @Value("${devdeck.apps-file}") Path path) throws IOException {
        this.mapper = mapper; this.path = path.toAbsolutePath();
        Files.createDirectories(this.path.getParent());
        try (var channel = FileChannel.open(lockPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE); var lock = channel.lock()) {
            if (Files.notExists(this.path)) writeAtomically(mapper, this.path, List.of());
            reload();
        }
    }
    private Path lockPath() { return path.resolveSibling(path.getFileName() + ".lock"); }
    private String digest() throws IOException {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    private void reload() throws IOException {
        if (Files.size(path) > 65536) throw new IOException("Application registry exceeds size limit");
        var apps = mapper.readerFor(RegisteredApp[].class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .<RegisteredApp[]>readValue(path.toFile());
        var index = new LinkedHashMap<String, RegisteredApp>();
        if (apps.length > 128) throw new IOException("Application registry exceeds count limit");
        for (var app : apps) if (index.putIfAbsent(app.id(), app) != null) throw new IOException("Duplicate application ID");
        entries = Collections.unmodifiableMap(index); revision = digest();
    }
    record View(String revision, List<RegisteredApp> applications) {}
    synchronized View ownerView() { return new View(revision, List.copyOf(entries.values())); }
    synchronized void approve(RegisteredApp app, String expected) throws IOException {
        try (var channel = FileChannel.open(lockPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE); var lock = channel.lock()) {
            if (expected == null || !expected.equals(revision) || !expected.equals(digest())) {
                reload(); throw new ResponseStatusException(HttpStatus.CONFLICT, "Application definitions changed; reload before approving");
            }
            var next = new LinkedHashMap<>(entries); next.put(app.id(), app);
            if (next.size() > 128 || mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(List.copyOf(next.values())).length > 65536) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Application registry limit exceeded");
            writeAtomically(mapper, path, List.copyOf(next.values()));
            entries = Collections.unmodifiableMap(next); revision = digest();
        }
    }
    static void writeAtomically(ObjectMapper mapper, Path file, List<RegisteredApp> apps) throws IOException {
        var temp = Files.createTempFile(file.getParent(), ".apps-", ".tmp");
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(temp.toFile(), apps);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }
    Collection<RegisteredApp> list() { return entries.values(); }
    Optional<RegisteredApp> find(String id) { return Optional.ofNullable(entries.get(id)); }
}
