package dev.devdeck.apps;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

record RegisteredApp(String id, String name, String icon, String executable, URI url,
                     List<String> arguments, boolean enabled) {
    static final String ID = "[a-z0-9][a-z0-9_-]{0,63}";

    RegisteredApp {
        if (id == null || !id.matches(ID) || name == null || name.isBlank() || icon == null || icon.isBlank())
            throw new IllegalArgumentException("Invalid app metadata");
        arguments = arguments == null ? List.of() : arguments;
        if (name.length() > 128 || icon.length() > 64 || arguments.size() > 32 || arguments.stream().anyMatch(a -> a == null || a.length() > 2048 || a.indexOf(0) >= 0))
            throw new IllegalArgumentException("Application definition exceeds safe bounds");
        arguments = List.copyOf(arguments);
        if ((executable == null) == (url == null))
            throw new IllegalArgumentException("Specify exactly one app target");
        if (url != null && (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null
                || url.getUserInfo() != null || !arguments.isEmpty()))
            throw new IllegalArgumentException("Expected a configured HTTPS URL without credentials or arguments");
        if (executable != null && (!Path.of(executable).isAbsolute() || executable.startsWith("\\\\")
                || executable.startsWith("//") || !executable.toLowerCase(Locale.ROOT).endsWith(".exe")))
            throw new IllegalArgumentException("Expected an absolute local executable path");
    }

    record Summary(String id, String name, String icon, boolean enabled, String kind, String availability) {}
    Summary summary() { boolean present = executable == null || java.nio.file.Files.isRegularFile(Path.of(executable));
        return new Summary(id, name, icon, enabled && present, url == null ? "application" : "website", !enabled ? "DISABLED_BY_CONFIGURATION" : present ? "AVAILABLE" : "MISSING"); }
}
