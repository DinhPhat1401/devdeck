package dev.devdeck.system;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static dev.devdeck.system.ResourceModeManager.Mode.*;
import static dev.devdeck.system.ResourceModeManager.Preference.AUTO;

class ResourceModeTests {
    @TempDir Path directory;

    @Test void leasesGraceAndActiveStreamsDriveTransitions() {
        var time = new AtomicLong();
        var modes = new ResourceModeManager(time::get, 20000, 10000, null, true);
        assertEquals(STANDBY, modes.status(0, 0).mode());
        modes.heartbeat("client", "USB");
        assertEquals(ECO, modes.status(0, 0).mode());
        assertEquals(ACTIVE, modes.status(1, 0).mode());
        time.set(11000);
        assertEquals(ECO, modes.status(0, 1).mode());
        assertEquals(0, modes.status(0, 0).authenticatedClients());
        time.set(32000);
        assertEquals(STANDBY, modes.status(0, 0).mode());
        assertEquals(ACTIVE, modes.status(1, 0).mode());
    }

    @Test void batteryPolicyAndPersistedManualControl() {
        var path = directory.resolve("preference");
        var modes = new ResourceModeManager(() -> 0L, 20000, 10000, path, true);
        modes.battery(true);
        assertEquals(ECO, modes.status(1, 0).mode());
        modes.setPreference(ResourceModeManager.Preference.PAUSED);
        assertEquals(PAUSED, modes.status(1, 0).mode());
        var restarted = new ResourceModeManager(() -> 0L, 20000, 10000, path, true);
        assertEquals(PAUSED, restarted.status(1, 0).mode());
        restarted.setPreference(AUTO);
        assertEquals(ACTIVE, restarted.status(1, 0).mode());
    }
}
