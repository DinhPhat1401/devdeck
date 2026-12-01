package dev.devdeck.apps;

import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AppService {
    private final AppRegistry registry;
    private final AppLauncher launcher;

    List<RegisteredApp.Summary> list() {
        return registry.list().stream().map(RegisteredApp::summary).toList();
    }

    void launch(String id) { launch(id, null); }

    public void launch(String id, boolean url) { launch(id, Boolean.valueOf(url)); }

    private void launch(String id, Boolean url) {
        var app = registry.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (url != null && url != (app.url() != null)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Registered target has the wrong type");
        if (!app.enabled()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        try {
            launcher.launch(app);
        } catch (IOException | UnsupportedOperationException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}

