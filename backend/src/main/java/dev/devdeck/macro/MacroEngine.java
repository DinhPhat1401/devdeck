package dev.devdeck.macro;

import jakarta.annotation.PreDestroy;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static dev.devdeck.macro.MacroModel.*;

@Service
public class MacroEngine {
    record WorkspaceCatalog(List<Definition> workspaces) {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(MacroEngine.class);
    private final MacroFiles files;
    private final MacroActions actions;
    private final Path path;
    private final Map<String, Definition> workspaces = new LinkedHashMap<>();
    private final Map<String, Definition> macros;
    private final Map<UUID, Entry> executions;
    private final Set<UUID> cancelled = new HashSet<>();
    private final ExecutorService queue = Executors.newSingleThreadExecutor();
    private final ExecutorService stepWorker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1));

    MacroEngine(MacroFiles files, MacroActions actions, @Value("${devdeck.macro-state-file}") String path,
                @Value("${devdeck.workspaces-file}") String workspacePath) {
        this.files = files;
        this.actions = actions;
        this.path = Path.of(path);
        var data = files.read(this.path, Data.class, new Data(Map.of(), Map.of()));
        macros = new LinkedHashMap<>(data.macros());
        executions = new LinkedHashMap<>(data.executions());
        for (var profile : files.read(Path.of(workspacePath), WorkspaceCatalog.class, new WorkspaceCatalog(List.of())).workspaces()) {
            if (workspaces.size() >= 64 || workspaces.putIfAbsent(profile.id(), profile.validated()) != null)
                throw new IllegalStateException("Duplicate or excessive workspace profiles");
        }
        boolean interrupted = false;
        for (var item : executions.entrySet()) {
            var entry = item.getValue();
            var run = entry.execution();
            if (active(run.state())) {
                item.setValue(new Entry(entry.owner(), entry.operation(), new Execution(run.id(), run.targetId(),
                        State.UNKNOWN, run.currentStep(), run.totalSteps(), run.progress(), run.results(),
                        "Backend restarted before execution finished", Instant.now())));
                interrupted = true;
            }
        }
        if (interrupted) save();
    }

    synchronized List<Definition> list(boolean workspace) {
        return List.copyOf((workspace ? workspaces : macros).values());
    }

    synchronized Definition put(String id, Definition definition, boolean create) {
        if (!id.equals(definition.id())) throw invalid("Macro ID does not match URL");
        if (create == macros.containsKey(id)) throw new ResponseStatusException(create ? HttpStatus.CONFLICT : HttpStatus.NOT_FOUND);
        if (create && macros.size() >= 64) throw new ResponseStatusException(HttpStatus.CONFLICT, "Macro limit reached");
        var previous = macros.put(id, definition.validated());
        try { save(); }
        catch (RuntimeException ex) {
            if (previous == null) macros.remove(id);
            else macros.put(id, previous);
            throw ex;
        }
        return definition;
    }

    synchronized void remove(String id) {
        var old = macros.remove(id);
        if (old == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try { save(); }
        catch (RuntimeException ex) { macros.put(id, old); throw ex; }
    }

    synchronized Execution start(String owner, String id, UUID key, boolean workspace) {
        requireId(id);
        String operation = workspace ? "workspace.activate" : "macro.execute";
        return accept(owner, id, key, operation, () -> (workspace ? workspaces : macros).get(id));
    }

    synchronized Execution process(String owner, String id, UUID key, Type action) {
        requireId(id);
        var parameters = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode().put("targetId", id);
        var definition = new Definition(id, id, 10_000, List.of(new Step("process", action, parameters, 8000, false)));
        return accept(owner, id, key, "process." + action.name().toLowerCase(Locale.ROOT), () -> definition);
    }

    private Execution accept(String owner, String id, UUID key, String operation,
                             java.util.function.Supplier<Definition> lookup) {
        var existing = executions.get(key);
        if (existing != null) {
            if (!existing.owner().equals(owner) || !existing.operation().equals(operation)
                    || !existing.execution().targetId().equals(id))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Execution key has already been used");
            return existing.execution();
        }
        var definition = lookup.get();
        if (definition == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var expiry = Instant.now().minus(Duration.ofHours(24));
        executions.values().removeIf(e -> !active(e.execution().state()) && e.execution().updatedAt().isBefore(expiry));
        if (executions.size() >= 256 || executions.values().stream().filter(e -> active(e.execution().state())).count() >= 8)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Execution capacity reached");
        var pending = new Execution(key, id, State.PENDING, 0, definition.steps().size(), 0, List.of(), "Queued", Instant.now());
        executions.put(key, new Entry(owner, operation, pending));
        try { save(); }
        catch (RuntimeException ex) { executions.remove(key); throw ex; }
        queue.submit(() -> execute(key, definition));
        return pending;
    }

    public synchronized dev.devdeck.connection.IdempotencyStore.Status commandStatus(String owner, String operation, UUID id) {
        var entry = executions.get(id);
        if (entry == null || !entry.owner().equals(owner) || !entry.operation().equals(operation))
            return new dev.devdeck.connection.IdempotencyStore.Status(id.toString(), operation, "unknown", null);
        var run = entry.execution();
        String status = switch (run.state()) {
            case PENDING, RUNNING -> "pending";
            case UNKNOWN -> "unknown";
            default -> "completed";
        };
        return new dev.devdeck.connection.IdempotencyStore.Status(id.toString(), operation, status, run.updatedAt());
    }

    synchronized List<Execution> history(String owner) {
        return executions.values().stream().filter(e -> e.owner().equals(owner)).map(Entry::execution)
                .sorted(Comparator.comparing(Execution::updatedAt).reversed()).toList();
    }

    synchronized Execution get(String owner, UUID id) {
        var entry = executions.get(id);
        if (entry == null || !entry.owner().equals(owner)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return entry.execution();
    }

    @org.springframework.context.event.EventListener
    public synchronized void revoked(dev.devdeck.connection.DeviceCredentialStore.DeviceRevoked event) {
        for (var item : new java.util.ArrayList<>(executions.entrySet())) {
            if (item.getValue().owner().equals(event.deviceId()) && active(item.getValue().execution().state()))
                cancel(event.deviceId(), item.getKey());
        }
    }

    synchronized Execution cancel(String owner, UUID id) {
        var run = get(owner, id);
        if (run.state() == State.PENDING) {
            update(id, State.CANCELLED, 0, List.of(), "Cancelled before execution");
        } else if (run.state() == State.RUNNING) {
            cancelled.add(id);
            update(id, State.RUNNING, run.currentStep(), run.results(), "Cancellation requested");
        }
        return get(owner, id);
    }

    private void execute(UUID id, Definition definition) {
        var results = new ArrayList<StepResult>();
        int index = 0;
        try {
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(definition.timeoutMs());
            for (var step : definition.steps()) {
                synchronized (this) {
                    if (!active(executions.get(id).execution().state())) return;
                    if (cancelled.contains(id)) {
                        update(id, State.CANCELLED, index, results, "Cancelled before next step");
                        return;
                    }
                    if (deadline - System.nanoTime() <= 0) {
                        update(id, failureState(results), index, results, "Execution timed out");
                        return;
                    }
                    update(id, State.RUNNING, ++index, results, "Running " + step.id());
                }

                Future<StepResult> task;
                try { task = stepWorker.submit(() -> {
                    synchronized (this) { if (cancelled.contains(id) || !active(executions.get(id).execution().state())) return new StepResult(step.id(), "SKIPPED", "Authorization revoked or execution cancelled before dispatch"); }
                    return actions.run(step);
                }); }
                catch (RejectedExecutionException ex) {
                    update(id, failureState(results), index, results, "Previous action is still stopping");
                    return;
                }
                try {
                    long budget = Math.min(deadline - System.nanoTime(), TimeUnit.MILLISECONDS.toNanos(step.timeoutMs()));
                    long end = System.nanoTime() + Math.max(0, budget);
                    while (true) {
                        long remaining = end - System.nanoTime();
                        if (remaining <= 0) throw new TimeoutException();
                        try {
                            results.add(task.get(Math.min(remaining, TimeUnit.MILLISECONDS.toNanos(100)), TimeUnit.NANOSECONDS));
                            break;
                        } catch (TimeoutException waiting) {
                            synchronized (this) {
                                if (step.type() == Type.DELAY && cancelled.contains(id)) {
                                    task.cancel(true);
                                    update(id, State.CANCELLED, index, results, "Cancelled during delay");
                                    return;
                                }
                            }
                        }
                    }
                } catch (TimeoutException ex) {
                    task.cancel(true);
                    boolean uncertain = step.type() != Type.DELAY && step.type() != Type.CHECK_SERVICE_HEALTH;
                    results.add(new StepResult(step.id(), uncertain ? "UNKNOWN" : "FAILED", "Action timed out"));
                    update(id, uncertain ? State.UNKNOWN : failureState(results), index, results, "Action timed out");
                    return;
                } catch (ExecutionException ex) {
                    var cause = ex.getCause();
                    boolean uncertain = cause instanceof dev.devdeck.control.WindowsAgentClient.AgentOperationException agent
                            ? agent.outcomeUnknown()
                            : step.type() != Type.DELAY && step.type() != Type.CHECK_SERVICE_HEALTH
                                && !(cause instanceof ResponseStatusException http && http.getStatusCode().is4xxClientError());
                    if (uncertain) {
                        results.add(new StepResult(step.id(), "UNKNOWN", "Action may have executed; acknowledgement was not verified"));
                        update(id, State.UNKNOWN, index, results, "Stopped because the action outcome is unknown");
                        return;
                    }
                    String reason = cause instanceof ResponseStatusException http && http.getReason() != null
                            ? http.getReason() : "Action failed or its result could not be verified";
                    results.add(new StepResult(step.id(), "FAILED", reason));
                    if (!step.continueOnError()) {
                        update(id, failureState(results), index, results, "Stopped on action error");
                        return;
                    }
                }
            }
            synchronized (this) {
                var failed = results.stream().anyMatch(r -> r.status().equals("FAILED"));
                var state = cancelled.contains(id) ? State.CANCELLED : failed ? failureState(results) : State.COMPLETED;
                update(id, state, index, results, state == State.CANCELLED ? "Cancellation requested during final step" : "Execution finished");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            update(id, State.UNKNOWN, index, results, "Backend stopped during execution");
        } catch (RuntimeException ex) {
            update(id, State.UNKNOWN, index, results, "Unable to complete execution safely");
        } finally {
            synchronized (this) { cancelled.remove(id); }
        }
    }

    private synchronized void update(UUID id, State state, int index, List<StepResult> results, String message) {
        var entry = executions.get(id);
        if (state == State.FAILED || state == State.PARTIALLY_COMPLETED || state == State.UNKNOWN)
            LOG.atWarn().addKeyValue("event", "execution.error").addKeyValue("state", state.name())
                    .addKeyValue("step", index).log("Automation ended without full confirmation");
        var previous = entry.execution();
        int progress = 100 * results.size() / previous.totalSteps();
        var view = new Execution(id, previous.targetId(), state, index, previous.totalSteps(), progress,
                List.copyOf(results), message, Instant.now());
        executions.put(id, new Entry(entry.owner(), entry.operation(), view));
        save();
    }

    static boolean active(State state) { return state == State.PENDING || state == State.RUNNING; }
    private static State failureState(List<StepResult> results) {
        return results.stream().anyMatch(r -> r.status().equals("COMPLETED") || r.status().equals("SENT"))
                ? State.PARTIALLY_COMPLETED : State.FAILED;
    }

    private void save() { files.write(path, new Data(macros, executions)); }

    @PreDestroy
    void close() { queue.shutdownNow(); stepWorker.shutdownNow(); }
}

