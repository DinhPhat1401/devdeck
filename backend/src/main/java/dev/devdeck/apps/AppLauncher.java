package dev.devdeck.apps;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import org.springframework.stereotype.Component;

@Component
class AppLauncher {
    void launch(RegisteredApp app) throws IOException {
        if (app.url() != null) {
            // Spring Boot normally enables headless AWT. Windows opens HTTPS links
            // through its registered desktop handler using explorer.exe.
            if (System.getProperty("os.name").startsWith("Windows")) {
                var explorer = Path.of(System.getenv("SystemRoot"), "explorer.exe");
                start(new ProcessBuilder(explorer.toString(), app.url().toASCIIString()));
            } else {
                Desktop.getDesktop().browse(app.url());
            }
            return;
        }
        if (!Files.isRegularFile(Path.of(app.executable()))) throw new IOException("Executable unavailable");
        var command = new ArrayList<String>();
        command.add(app.executable());
        command.addAll(app.arguments());
        start(new ProcessBuilder(command));
    }

    private void start(ProcessBuilder builder) throws IOException {
        builder.environment().remove("DEVDECK_DEVICE_TOKEN");
        builder.environment().remove("DEVDECK_AGENT_TOKEN");
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD).start().getOutputStream().close();
    }
}
