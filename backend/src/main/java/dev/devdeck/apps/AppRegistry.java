package dev.devdeck.apps;

import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

@Repository
class AppRegistry {
    private final Map<String, RegisteredApp> entries;

    AppRegistry(ObjectMapper mapper, @Value("${devdeck.apps-file}") Path path) throws IOException {
        path = path.toAbsolutePath();
        Files.createDirectories(path.getParent());
        if (Files.notExists(path)) {
            // Serialize first-time initialization across backend processes.
            try (var channel = FileChannel.open(path.resolveSibling(path.getFileName() + ".lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE); var lock = channel.lock()) {
                if (Files.notExists(path)) writeAtomically(mapper, path, List.of());
            }
        }
        var apps = mapper.readerFor(RegisteredApp[].class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .<RegisteredApp[]>readValue(path.toFile());
        var index = new LinkedHashMap<String, RegisteredApp>();
        for (var app : apps) {
            if (index.putIfAbsent(app.id(), app) != null) throw new IOException("Duplicate application ID");
        }
        entries = Collections.unmodifiableMap(index);
    }

    static void writeAtomically(ObjectMapper mapper, Path file, List<RegisteredApp> apps) throws IOException {
        var temp = Files.createTempFile(file.getParent(), ".apps-", ".tmp");
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(temp.toFile(), apps);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    Collection<RegisteredApp> list() { return entries.values(); }
    Optional<RegisteredApp> find(String id) { return Optional.ofNullable(entries.get(id)); }
}
