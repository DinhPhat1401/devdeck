package dev.devdeck.system;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TelemetryEventsTests {
    private static Telemetry.Snapshot sample() {
        return new Telemetry.Snapshot(null, new Telemetry.Metrics(Instant.now(), null, null, null, null, null, null, null));
    }

    @Test void assignsMonotonicEventIdsAndCleansUpConnections() {
        var stream = new TelemetryEvents();
        try {
            var emitter = stream.connect(sample());
            assertEquals(1, stream.connectedClients());
            stream.publish(sample());
            stream.publish(sample());
            assertEquals(2, stream.currentSequence());
            emitter.complete();
            stream.disconnect(emitter);
            assertEquals(0, stream.connectedClients());
        } finally {
            stream.close();
        }
    }
}
