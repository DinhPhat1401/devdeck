package dev.devdeck.apps;

import java.net.URI;
import java.nio.file.*;
import java.util.List;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RegistryTests {
    @TempDir Path directory;
    @Test void createsEmptyThenReadsAtomicReplacement() throws Exception {
        var path = directory.resolve("apps.json");
        var mapper = new ObjectMapper();
        assertTrue(new AppRegistry(mapper, path).list().isEmpty());
        var app = new RegisteredApp("site", "Site", "globe", null, URI.create("https://example.org"), List.of(), true);
        AppRegistry.writeAtomically(mapper, path, List.of(app));
        assertEquals(app, new AppRegistry(mapper, path).find("site").orElseThrow());
        AppRegistry.writeAtomically(mapper, path, List.of(app, app));
        assertThrows(java.io.IOException.class, () -> new AppRegistry(mapper, path));
    }
    @Test void rejectsUnsafeTargets() {
        assertThrows(IllegalArgumentException.class, () -> new RegisteredApp("bad", "Bad", "app", "relative.exe", null, List.of(), true));
        assertThrows(IllegalArgumentException.class, () -> new RegisteredApp("bad", "Bad", "app", null, URI.create("file:///tmp"), List.of(), true));
    }
}
