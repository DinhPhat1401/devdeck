package dev.devdeck.system;

import java.time.Instant;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TelemetryTests {
    @Test void cpuUsesTickDeltasAndRejectsInvalidIntervals() {
        var old = new long[]{10, 0, 0, 100, 0, 0, 0, 0};
        var next = new long[]{30, 0, 0, 170, 10, 0, 0, 0};
        assertEquals(20.0, OshiProvider.cpuPercent(old, next));
        assertNull(OshiProvider.cpuPercent(null, next));
        assertNull(OshiProvider.cpuPercent(old, old));
        assertNull(OshiProvider.cpuPercent(next, old));
    }

    @Test void ratesUseActualElapsedTime() {
        assertEquals(100.0, OshiProvider.rate(100, 350, 2_500_000_000L));
        assertEquals(0.0, OshiProvider.rate(0, 0, 1));
        assertNull(OshiProvider.rate(10, 2, 1));
        assertNull(OshiProvider.rate(10, 12, 0));
    }

    @Test void readerDoesNotWaitForSlowCollector() throws Exception {
        var provider = mock(OshiProvider.class);
        var modes = new ResourceModeManager(() -> 0L, 0, 10000, null, true);
        modes.setPreference(ResourceModeManager.Preference.ACTIVE);
        var service = new TelemetryService(provider, mock(dev.devdeck.control.WindowsAgentClient.class), mock(TelemetryEvents.class), modes);
        var snapshot = new Telemetry.Snapshot(null,
                new Telemetry.Metrics(Instant.now(), null, null, null, null, null, null, null));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(provider.sample(1000, 10000, 45000)).thenReturn(snapshot).thenAnswer(invocation -> {
            entered.countDown();
            release.await(5, TimeUnit.SECONDS);
            return snapshot;
        });
        service.collect(ResourceModeManager.Mode.ACTIVE);
        var future = CompletableFuture.runAsync(() -> service.collect(ResourceModeManager.Mode.ACTIVE));
        try {
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            var observed = assertTimeoutPreemptively(java.time.Duration.ofSeconds(1), service::latest);
            assertEquals(snapshot.metrics().sampledAt(), observed.metrics().sampledAt());
            assertEquals("unavailable", observed.metrics().hardwareSensors().value().capabilities().get("cpuTemperature").status());
        } finally {
            release.countDown();
            future.get(5, TimeUnit.SECONDS);
        }
    }
}
