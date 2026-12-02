// Audit-only test: copy into isolated backend/src/test/java/dev/devdeck/macro/.
package dev.devdeck.macro;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static dev.devdeck.macro.MacroModel.*;
import static org.junit.jupiter.api.Assertions.*;

class MacroAmbiguityTests {
    @TempDir Path dir;
    @Test void uncertainActionStopsEvenWithContinueOnErrorAndIsNotReplayed() throws Exception {
        var files = new MacroFiles(new ObjectMapper().findAndRegisterModules());
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var actions = new MacroActions(null, null, null) {
            @Override StepResult run(Step step) {
                calls.incrementAndGet();
                throw new dev.devdeck.control.WindowsAgentClient.AgentOperationException(HttpStatus.SERVICE_UNAVAILABLE, true, null);
            }
        };
        var engine = new MacroEngine(files, actions, dir.resolve("ledger2.json").toString(), dir.resolve("workspace2.json").toString());
        try {
            var step = new Step("media", Type.MEDIA_NEXT, JsonNodeFactory.instance.objectNode(), 3000, true);
            var next = new Step("next", Type.MEDIA_NEXT, JsonNodeFactory.instance.objectNode(), 3000, false);
            engine.put("audit", new Definition("audit", "Audit", 5000, List.of(step, next)), true);
            var id = UUID.randomUUID();
            engine.start("audit-device", "audit", id, false);
            for (int i = 0; i < 300 && MacroEngine.active(engine.get("audit-device", id).state()); i++) Thread.sleep(10);
            assertEquals(State.UNKNOWN, engine.get("audit-device", id).state());
            assertEquals("UNKNOWN", engine.get("audit-device", id).results().getFirst().status());
            assertEquals(State.UNKNOWN, engine.start("audit-device", "audit", id, false).state());
            assertEquals(1, calls.get());
        } finally { engine.close(); }
    }
    @Test void lostAgentAcknowledgementMustRemainUnknown() throws Exception {
        var files = new MacroFiles(new ObjectMapper().findAndRegisterModules());
        var actions = new MacroActions(null, null, null) {
            @Override StepResult run(Step step) {
                // Simulates WindowsAgentClient's mapping when a response is lost after dispatch.
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
            }
        };
        var engine = new MacroEngine(files, actions, dir.resolve("ledger.json").toString(), dir.resolve("workspace.json").toString());
        try {
            var step = new Step("volume", Type.SET_VOLUME, JsonNodeFactory.instance.objectNode().put("value", 50), 3000, false);
            engine.put("audit", new Definition("audit", "Audit", 5000, List.of(step)), true);
            var id = UUID.randomUUID();
            engine.start("audit-device", "audit", id, false);
            for (int i = 0; i < 300 && MacroEngine.active(engine.get("audit-device", id).state()); i++) Thread.sleep(10);
            assertEquals(State.UNKNOWN, engine.get("audit-device", id).state());
        } finally { engine.close(); }
    }
}
