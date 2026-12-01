package dev.devdeck.dashboard;

import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class DashboardRepository {
    private final ObjectMapper mapper;
    private final Path file;

    DashboardRepository(ObjectMapper mapper, @Value("${devdeck.dashboard-file}") String file) {
        this.mapper = mapper;
        this.file = Path.of(file).toAbsolutePath();
    }

    synchronized DashboardLayout load() {
        if (Files.notExists(file)) return defaults();
        try {
            if (Files.size(file) > 262144) throw new IOException("Dashboard file exceeds size limit");
            return mapper.readerFor(DashboardLayout.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .<DashboardLayout>readValue(file.toFile()).validated();
        } catch (IOException | ResponseStatusException ex) {
            throw new IllegalStateException("Cannot read the local dashboard layout", ex);
        }
    }

    synchronized DashboardLayout save(JsonNode input) {
        if (input == null || input.toString().length() > 65536)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dashboard input is too large");
        DashboardLayout validated;
        try {
            validated = mapper.readerFor(DashboardLayout.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                    .without(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                    .<DashboardLayout>readValue(input).validated();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid dashboard layout");
        }
        var current = load();
        if (validated.revision() != current.revision())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Layout was modified by another device");
        var updated = new DashboardLayout(2, current.revision() + 1, validated.workspaces());
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent());
            temporary = Files.createTempFile(file.getParent(), ".dashboard-", ".tmp");
            mapper.writeValue(temporary.toFile(), updated);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return updated;
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot write dashboard layout atomically", ex);
        } finally {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) {}
        }
    }

    static DashboardLayout defaults() {
        return new DashboardLayout(2, 0, List.of(new DashboardLayout.Workspace("desk", "Desk", List.of(
                new DashboardLayout.Page("overview", "Overview", List.of(
                        widget("connection", "Connection"), widget("clock", "Clock"), widget("cpu", "CPU usage"),
                        widget("ram", "RAM usage"), widget("volume", "Master volume"), widget("gpu", "GPU usage")))))));
    }

    private static DashboardLayout.Widget widget(String type, String title) {
        return new DashboardLayout.Widget(type, type, title, null, null, 1, 1, null, null);
    }
}
