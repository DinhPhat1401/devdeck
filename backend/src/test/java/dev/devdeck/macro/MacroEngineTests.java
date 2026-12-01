package dev.devdeck.macro;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static dev.devdeck.macro.MacroModel.*;

class MacroEngineTests {
    @TempDir Path dir;
    final MacroFiles files = new MacroFiles(new ObjectMapper().findAndRegisterModules());

    @Test void rejectsUnexpectedParametersAndUnsafeTargets() {
        var params = JsonNodeFactory.instance.objectNode().put("targetId", "editor").put("command", "anything");
        assertThrows(ResponseStatusException.class, () -> new Step("launch", Type.LAUNCH_APP, params, 5000, false).validate());
        assertThrows(ResponseStatusException.class, () -> new Step("volume", Type.SET_VOLUME,
                JsonNodeFactory.instance.objectNode().put("value", 101), 5000, false).validate());
        assertThrows(ResponseStatusException.class, () -> new Definition("test", "Test", 3000,
                List.of(delay("same", 0, 500), delay("same", 0, 500))).validated());
    }

    @Test void runsSequentiallyAndDeduplicatesAcrossIndependentObservers() throws Exception {
        var calls = new ArrayList<String>();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var actions = new MacroActions(null, null, null) {
            @Override StepResult run(Step step) throws Exception {
                calls.add(step.id());
                entered.countDown();
                assertTrue(release.await(3, TimeUnit.SECONDS));
                return super.run(step);
            }
        };
        var engine = engine(actions);
        try {
            engine.put("test", new Definition("test", "Test", 5000, List.of(delay("first", 0, 3000), delay("second", 0, 3000))), true);
            var first = UUID.randomUUID();
            engine.start("device", "test", first, false);
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            assertEquals(first, engine.start("device", "test", first, false).id());
            assertEquals("pending", engine.commandStatus("device", "macro.execute", first).state());
            var second = UUID.randomUUID();
            assertEquals(State.PENDING, engine.start("device", "test", second, false).state());
            assertEquals(State.CANCELLED, engine.cancel("device", second).state());
            assertThrows(ResponseStatusException.class, () -> engine.get("other", first));
            release.countDown();
            assertEquals(State.COMPLETED, finish(engine, first).state());
            assertEquals(List.of("first", "second"), calls);
            assertEquals(100, engine.get("device", first).progress());
        } finally { release.countDown(); engine.close(); }
    }

    @Test void cancelsDelayAndEnforcesOverallTimeout() throws Exception {
        var engine = engine(new MacroActions(null, null, null));
        try {
            engine.put("test", new Definition("test", "Test", 3000, List.of(delay("wait", 2000, 2500))), true);
            var key = UUID.randomUUID();
            engine.start("device", "test", key, false);
            engine.cancel("device", key);
            assertEquals(State.CANCELLED, finish(engine, key).state());
            engine.put("test", new Definition("test", "Test", 100, List.of(delay("wait", 1000, 1500))), false);
            var timed = UUID.randomUUID();
            engine.start("device", "test", timed, false);
            assertEquals(State.FAILED, finish(engine, timed).state());
        } finally { engine.close(); }
    }

    @Test void restartMarksActiveRecordsUnknownAndNeverDispatchesAgain() {
        var id = UUID.randomUUID();
        var run = new Execution(id, "test", State.RUNNING, 1, 2, 0, List.of(), "Running", Instant.now());
        files.write(dir.resolve("ledger.json"), new Data(Map.of(), Map.of(id, new Entry("device", "macro.execute", run))));
        var calls = new AtomicInteger();
        var engine = engine(new MacroActions(null, null, null) {
            @Override StepResult run(Step step) {
                calls.incrementAndGet();
                return new StepResult(step.id(), "COMPLETED", "test");
            }
        });
        try {
            assertEquals(State.UNKNOWN, engine.get("device", id).state());
            assertEquals(State.UNKNOWN, engine.start("device", "test", id, false).state());
            assertEquals(0, calls.get());
        } finally { engine.close(); }
    }

    @Test void processDefinitionsRejectRemoteHealthAndStopRequiresLiveOwnership() {
        var catalog = dir.resolve("processes.json");
        var unsafe = new ManagedProcesses.Definition("dev", "Dev", "C:/dev/java.exe", List.of(),
                "C:/dev", Map.of(), java.net.URI.create("http://example.invalid:80/status"), null, false);
        assertThrows(ResponseStatusException.class, unsafe::validate);
        var managed = new ManagedProcesses(files, catalog.toString(), dir.resolve("ownership.json").toString());
        assertThrows(ResponseStatusException.class, () -> managed.stop("dev"));
        assertThrows(ResponseStatusException.class, () -> managed.start("dev"));
    }

    @Test void unsupportedActionStopsOrContinuesAsConfigured() throws Exception {
        var engine = engine(new MacroActions(null, null, null) {
            @Override StepResult run(Step step) throws Exception {
                if (step.type() == Type.SET_VOLUME)
                    throw new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Capability unavailable");
                return super.run(step);
            }
        });
        try {
            var volume = new Step("volume", Type.SET_VOLUME, JsonNodeFactory.instance.objectNode().put("value", 50), 1000, true);
            engine.put("test", new Definition("test", "Test", 3000, List.of(volume, delay("wait", 1, 500))), true);
            var key = UUID.randomUUID();
            engine.start("device", "test", key, false);
            var result = finish(engine, key);
            assertEquals(State.PARTIALLY_COMPLETED, result.state());
            assertEquals("Capability unavailable", result.results().getFirst().message());
        } finally { engine.close(); }
    }

    private MacroEngine engine(MacroActions actions) {
        return new MacroEngine(files, actions, dir.resolve("ledger.json").toString(), dir.resolve("workspaces.json").toString());
    }

    private static Step delay(String id, int milliseconds, int timeout) {
        return new Step(id, Type.DELAY, JsonNodeFactory.instance.objectNode().put("milliseconds", milliseconds), timeout, false);
    }

    private static Execution finish(MacroEngine engine, UUID id) throws InterruptedException {
        for (int i = 0; i < 300; i++) {
            var result = engine.get("device", id);
            if (!MacroEngine.active(result.state())) return result;
            Thread.sleep(10);
        }
        throw new AssertionError("Execution did not finish");
    }
}
