package dev.devdeck.connection;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class ServerIdentityStore {
    private final String id;

    ServerIdentityStore(@Value("${devdeck.server-id-file:${user.home}/.devdeck/server-id}") String file) {
        var path = Path.of(file);
        try {
            var existing = Files.isRegularFile(path) ? Files.readString(path).trim() : "";
            if (Files.exists(path)) {
                try { id = UUID.fromString(existing).toString(); return; }
                catch (IllegalArgumentException ex) { throw new IllegalStateException("Invalid existing server identity; explicit recovery required", ex); }
            }
            id = UUID.randomUUID().toString();
            writeAtomically(path, id);
        } catch (IOException e) { throw new IllegalStateException("Server identity could not be stored", e); }
    }

    private void writeAtomically(Path path, String value) throws IOException {
        Files.createDirectories(path.toAbsolutePath().getParent());
        var temp = Files.createTempFile(path.toAbsolutePath().getParent(), ".server-id-", ".tmp");
        try {
            Files.writeString(temp, value);
            try { Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }

    String id() { return id; }
}
