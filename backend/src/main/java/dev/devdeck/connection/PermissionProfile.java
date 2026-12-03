package dev.devdeck.connection;

public enum PermissionProfile {
    MONITOR_ONLY, BASIC_CONTROL, FULL_CONTROL;

    public boolean permits(String method, String path) {
        if (path.startsWith("/api/v1/local/") || path.startsWith("/api/v1/pairing/devices")) return false;
        if (path.equals("/api/v1/pairing/self/revoke")) return "POST".equals(method);
        if (path.startsWith("/api/v1/connection/")) return true;
        if ("GET".equals(method) && (path.matches("/api/v1/system/(info|metrics|capabilities|capability-registry|events)")
                || path.equals("/api/v1/dashboard"))) return true;
        if (ordinal() >= BASIC_CONTROL.ordinal() && (path.matches("/api/v1/(audio|displays|microphone|media)(/.*)?")
                || path.equals("/api/v1/controls/capabilities") || "GET".equals(method) && path.startsWith("/api/v1/commands/"))) return true;
        return this == FULL_CONTROL;
    }
}
