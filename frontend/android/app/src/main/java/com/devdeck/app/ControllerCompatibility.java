package com.devdeck.app;
/** Product UI baseline includes Tailwind 4, above Capacitor's own minimum WebView. */
public final class ControllerCompatibility {
    private ControllerCompatibility() {}
    public static boolean supportsWebView(String version) {
        if (version == null) return false;
        try { return Integer.parseInt(version.split("\\.")[0]) >= 111; }
        catch (RuntimeException ignored) { return false; }
    }
}
