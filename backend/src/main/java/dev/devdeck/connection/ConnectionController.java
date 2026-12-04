package dev.devdeck.connection;

import dev.devdeck.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class ConnectionController {
    record Status(String serverId, String serverName, String serverVersion, String connectionState,
                  String transport, boolean authenticated, boolean usbTunnelAvailable, Instant timestamp,
                  String backendStatus, String windowsAgentStatus, String certificateSha256, PermissionProfile permissionProfile, String usbClientAttribution) {}
    private final ServerIdentityStore identity;
    private final dev.devdeck.system.ResourceModeManager modes;
    private final dev.devdeck.control.WindowsAgentClient agent;
    @Value("${devdeck.network.enabled:false}") private boolean networkEnabled;
    @Value("${devdeck.network.certificate-sha256:}") private String certificateSha256;
    private final DeviceCredentialStore credentials;
    private final LanLifecycle lan;
    @Value("${devdeck.product-version:unknown}") private String productVersion;
    @Value("${devdeck.network.usb-port:8444}") private int usbPort;

    @GetMapping("/api/v1/connection/status")
    ApiResponse<Status> status(HttpServletRequest request, Authentication authentication) {
        var address = request.getRemoteAddr();
        boolean loopback = isLoopback(address);
        String agentState = "UNAVAILABLE";
        boolean usbTunnelAvailable = false;
        try {
            var adb = agent.adbStatus();
            if (adb != null) { agentState = adb.state(); usbTunnelAvailable = adb.available(); }
        } catch (org.springframework.web.server.ResponseStatusException ignored) { }
        String transport = loopback ? (!"legacy".equals(authentication.getName()) && usbTunnelAvailable && request.isSecure() && request.getLocalPort() == usbPort ? "USB" : "LOOPBACK") : "WIFI";
        modes.heartbeat(authentication.getName(), transport);
        return ApiResponse.ok("Authenticated connection status", new Status(identity.id(), localName(), productVersion,
                "CONNECTED", transport, true, usbTunnelAvailable, Instant.now(), "UP", agentState, certificateSha256, credentials.profile(authentication.getName()), "UNAVAILABLE_GLOBAL_TUNNEL_ONLY"));
    }

    @org.springframework.web.bind.annotation.PostMapping("/api/v1/connection/ack")
    ApiResponse<Map<String, String>> acknowledgement() {
        return ApiResponse.ok("Diagnostic acknowledgement", Map.of("status", "accepted"));
    }

    @GetMapping("/api/v1/connection/health")
    ApiResponse<Map<String, String>> health() {
        return ApiResponse.ok("Backend connection is available", Map.of("status", "UP"));
    }

    @GetMapping("/api/v1/connection/capabilities")
    ApiResponse<Map<String, Boolean>> capabilities() {
        boolean usb = false;
        try { usb = agent.adbStatus().available(); }
        catch (org.springframework.web.server.ResponseStatusException ignored) { }
        return ApiResponse.ok("Connection capabilities", Map.of("wifi", lan.status().enabled(), "usb", usb,
                "nativeTelemetry", true, "pairing", true));
    }

    private String localName() {
        try { return InetAddress.getLocalHost().getHostName(); }
        catch (Exception e) { return "DEVDECK computer"; }
    }

    private boolean isLoopback(String value) {
        try { return InetAddress.getByName(value).isLoopbackAddress(); }
        catch (Exception e) { return false; }
    }
}
