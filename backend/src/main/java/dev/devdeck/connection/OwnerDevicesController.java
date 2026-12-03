package dev.devdeck.connection;

import dev.devdeck.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class OwnerDevicesController {
    record Decision(boolean approve, @NotNull PermissionProfile profile) {}
    record Profile(@NotNull PermissionProfile profile) {}
    private final OwnerAuthorization owner;
    private final PairingService pairing;
    private final DeviceCredentialStore devices;
    private final ServerIdentityStore identity;
    private final LanLifecycle lan;
    @Value("${devdeck.network.keystore:}") private String keystore;
    @Value("${devdeck.network.keystore-password:}") private String password;
    @Value("${devdeck.network.bind-address:}") private String address;
    @Value("${devdeck.network.enabled:false}") private boolean lanEnabled;
    @Value("${devdeck.network.usb-port:8444}") private int usbPort;
    @Value("${devdeck.network.wifi-port:8443}") private int wifiPort;

    @PostMapping("/api/v1/local/browser-session")
    ApiResponse<Map<String,Object>> browser(HttpServletRequest request) {
        owner.require(request); var grant = devices.issueBrowser();
        return ApiResponse.ok("Short-lived local browser access", Map.of("token", grant.token(), "expiresAt", grant.expiresAt()));
    }
    @GetMapping("/api/v1/local/lan")
    ApiResponse<Map<String,Object>> network(HttpServletRequest request) {
        owner.require(request); return ApiResponse.ok("LAN configuration", Map.of("policy", lan.policy(), "status", lan.status(), "interfaces", lan.interfaces()));
    }
    @PutMapping("/api/v1/local/lan")
    ApiResponse<LanLifecycle.Status> network(@RequestBody LanLifecycle.Policy policy, HttpServletRequest request) {
        owner.require(request); lan.configure(policy); return ApiResponse.ok("LAN change scheduled; verify actual listener status", lan.status());
    }
    @PostMapping("/api/v1/local/pairing/open")
    ApiResponse<Map<String,Object>> open(HttpServletRequest request) throws Exception {
        owner.require(request);
        // Read actual protected TLS material, never a client-supplied/self-reported pin.
        var store = KeyStore.getInstance("PKCS12");
        try (var input = Files.newInputStream(Path.of(keystore))) { store.load(input, password.toCharArray()); }
        var aliases = store.aliases(); java.security.cert.X509Certificate certificate = null;
        while (aliases.hasMoreElements()) {
            var alias = aliases.nextElement();
            if (store.isKeyEntry(alias)) { certificate = (java.security.cert.X509Certificate) store.getCertificate(alias); break; }
        }
        if (certificate == null) throw new IllegalStateException("Host TLS identity unavailable");
        certificate.checkValidity();
        String hostname = "devdeck-" + identity.id().replace("-", "") + ".local";
        var sans = certificate.getSubjectAlternativeNames();
        if (sans == null || sans.stream().noneMatch(san -> Integer.valueOf(2).equals(san.get(0)) && hostname.equals(san.get(1))))
            throw new IllegalStateException("Run production setup certificate renewal to provision the stable host SAN");
        String pin = HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(certificate.getPublicKey().getEncoded()));
        var invitation = pairing.invite();
        return ApiResponse.ok("Scan locally and compare verification before approval", Map.ofEntries(
                Map.entry("version", 2), Map.entry("sessionId", invitation.sessionId()), Map.entry("pairingCode", invitation.code()),
                Map.entry("expiresAt", invitation.expiresAt()), Map.entry("serverId", identity.id()), Map.entry("serverName", PairingService.localName()),
                Map.entry("hostname", hostname), Map.entry("certificateSha256", "SPKI:" + pin), Map.entry("usbPort", usbPort),
                Map.entry("wifiPort", wifiPort), Map.entry("wifiAddress", lan.status().enabled() ? lan.status().address() : "")));
    }
    @PostMapping("/api/v1/local/pairing/cancel")
    ApiResponse<Void> cancel(HttpServletRequest request) { owner.require(request); pairing.cancel(); return ApiResponse.ok("Pairing cancelled", null); }
    @GetMapping("/api/v1/local/pairing/pending")
    ApiResponse<PairingService.Pending> pending(HttpServletRequest request) { owner.require(request); return ApiResponse.ok("Pairing request", pairing.pending()); }
    @PostMapping("/api/v1/local/pairing/{id}/decision")
    ApiResponse<Void> decide(@PathVariable String id, @Valid @RequestBody Decision decision, HttpServletRequest request) {
        owner.require(request); pairing.decide(id, decision.approve(), decision.profile()); return ApiResponse.ok("Pairing decision recorded", null);
    }
    @GetMapping("/api/v1/local/devices")
    ApiResponse<List<DeviceCredentialStore.Summary>> devices(HttpServletRequest request) { owner.require(request); return ApiResponse.ok("Trusted devices", devices.list()); }
    @PutMapping("/api/v1/local/devices/{id}/profile")
    ApiResponse<Void> profile(@PathVariable String id, @Valid @RequestBody Profile body, HttpServletRequest request) {
        owner.require(request); devices.setProfile(id, body.profile()); return ApiResponse.ok("Permissions changed; access sessions invalidated", null);
    }
    @PostMapping("/api/v1/local/devices/{id}/revoke")
    ApiResponse<Void> revoke(@PathVariable String id, HttpServletRequest request) { owner.require(request); devices.revoke(id); return ApiResponse.ok("Device revoked", null); }
}
