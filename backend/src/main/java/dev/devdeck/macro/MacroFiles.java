package dev.devdeck.macro;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import org.springframework.stereotype.Component;

@Component
class MacroFiles {
    private final ObjectMapper mapper;

    MacroFiles(ObjectMapper mapper) { this.mapper = mapper; }

    <T> T read(Path path, Class<T> type, T absent) {
        if (Files.notExists(path)) return absent;
        try {
            return mapper.readerFor(type)
                    .with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(path.toFile());
        } catch (IOException ex) {
            throw new IllegalStateException("Invalid local DEVDECK configuration: " + path.getFileName(), ex);
        }
    }

    void write(Path path, Object value) {
        var absolute = path.toAbsolutePath();
        Path temp = null;
        try {
            Files.createDirectories(absolute.getParent());
            temp = Files.createTempFile(absolute.getParent(), ".devdeck-", ".tmp");
            mapper.writeValue(temp.toFile(), value);
            try {
                Files.move(temp, absolute, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not write DEVDECK macro state", ex);
        } finally {
            if (temp != null) try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
        }
    }
}
