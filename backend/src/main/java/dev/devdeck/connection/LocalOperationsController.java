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

    LocalOperationsController(PairingService pairing, ConfigurableApplicationContext context,
                              @Value("${DEVDECK_OPERATOR_TOKEN:}") String token,
                              @Value("${server.port:8080}") int port) {
        this.pairing = pairing;
        this.context = context;
        this.token = token;
        this.port = port;
    }

    @PostMapping("/api/v1/local/pair")
    ResponseEntity<ApiResponse<PairingService.Invitation>> pair(HttpServletRequest request) {
        authorize(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok("Pairing invitation", pairing.invite()));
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
