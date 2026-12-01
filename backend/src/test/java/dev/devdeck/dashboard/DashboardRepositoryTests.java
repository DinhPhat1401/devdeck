package dev.devdeck.dashboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class DashboardRepositoryTests {
    @TempDir Path temp;
    final ObjectMapper mapper = new ObjectMapper();

    @Test void savesMigratedLayoutAndRejectsConcurrentOverwrite() throws Exception {
        var file = temp.resolve("dashboard.json").toString();
        var repository = new DashboardRepository(mapper, file);
        var legacy = mapper.readTree("""
            {"version":1,"revision":0,"workspaces":[{"id":"desk","name":"Desk","pages":[
                {"id":"first","name":"First","widgets":[{"id":"cpu","type":"cpu","title":"CPU"}]}
            ]}]}
            """);
        var saved = repository.save(legacy);
        assertEquals(2, saved.version());
        assertEquals(1, saved.revision());
        assertEquals(1, saved.workspaces().getFirst().pages().getFirst().widgets().getFirst().width());
        assertEquals(saved, new DashboardRepository(mapper, file).load());
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> repository.save(legacy)).getStatusCode().value());
    }

    @Test void rejectsUnsupportedTypesUnexpectedPropertiesAndInvalidSizes() throws Exception {
        var repository = new DashboardRepository(mapper, temp.resolve("dashboard.json").toString());
        for (String widget : new String[]{
                "{\"id\":\"cpu\",\"type\":\"shell\",\"title\":\"CPU\",\"width\":1,\"height\":1}",
                "{\"id\":\"cpu\",\"type\":\"cpu\",\"title\":\"CPU\",\"width\":5,\"height\":1}",
                "{\"id\":\"cpu\",\"type\":\"cpu\",\"title\":\"CPU\",\"width\":1,\"height\":1,\"url\":\"https://example.invalid\"}"
        }) {
            var input = mapper.readTree("""
                {"version":2,"revision":0,"workspaces":[{"id":"desk","name":"Desk","pages":[
                  {"id":"main","name":"Main","widgets":[%s]}]}]}
                """.formatted(widget));
            assertEquals(400, assertThrows(ResponseStatusException.class, () -> repository.save(input)).getStatusCode().value());
        }
        assertEquals(0, repository.load().revision());
    }
}
