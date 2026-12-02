package dev.devdeck.connection;

import dev.devdeck.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class LocalOperationsController {
    private final PairingService pairing;
    private final ConfigurableApplicationContext context;
    private final String token;
    private final int port;
    private final dev.devdeck.system.ResourceModeManager modes;
    private final dev.devdeck.system.TelemetryEvents events;

    LocalOperationsController(PairingService pairing, ConfigurableApplicationContext context,
                              dev.devdeck.system.ResourceModeManager modes, dev.devdeck.system.TelemetryEvents events,
                              @Value("${DEVDECK_OPERATOR_TOKEN:}") String token,
                              @Value("${server.port:8080}") int port) {
        this.pairing = pairing;
        this.context = context;
        this.token = token;
        this.port = port;
        this.modes = modes;
        this.events = events;
    }

    @PostMapping("/api/v1/local/pair")
    ResponseEntity<ApiResponse<PairingService.Invitation>> pair(HttpServletRequest request) {
        authorize(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok("Pairing invitation", pairing.invite()));
    }

    @GetMapping("/api/v1/local/monitor")
    ApiResponse<dev.devdeck.system.ResourceModeManager.Status> monitoring(HttpServletRequest request) {
        authorize(request);
        int eco = events.ecoClients();
        return ApiResponse.ok("Monitoring status", modes.status(Math.max(0, events.connectedClients() - eco), eco));
    }

    @PostMapping("/api/v1/local/monitor")
    ApiResponse<dev.devdeck.system.ResourceModeManager.Status> setMonitoring(
            @RequestParam dev.devdeck.system.ResourceModeManager.Preference preference, HttpServletRequest request) {
        authorize(request);
        modes.setPreference(preference);
        return monitoring(request);
    }

    @PostMapping("/api/v1/local/shutdown")
    ResponseEntity<Void> shutdown(HttpServletRequest request) {
        authorize(request);
        Thread.ofPlatform().name("devdeck-shutdown").start(() -> {
            try { Thread.sleep(400); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            SpringApplication.exit(context);
        });
        return ResponseEntity.accepted().build();
    }

    private void authorize(HttpServletRequest request) {
        var authorization = java.util.Objects.toString(request.getHeader(HttpHeaders.AUTHORIZATION), "");
        if (token.length() < 32 || request.getLocalPort() != port || !"127.0.0.1".equals(request.getLocalAddr())
                || !"127.0.0.1".equals(request.getRemoteAddr()) || request.getHeader(HttpHeaders.ORIGIN) != null
                || !MessageDigest.isEqual(("Bearer " + token).getBytes(StandardCharsets.UTF_8),
                        authorization.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
}
