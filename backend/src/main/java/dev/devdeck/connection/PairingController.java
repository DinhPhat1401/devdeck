package dev.devdeck.connection;

import dev.devdeck.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
class PairingController {
    record Begin(@NotBlank @Pattern(regexp="[0-9a-f-]{36}") String sessionId,
                 @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String pairingCode,
                 @NotBlank @Size(max=64) @Pattern(regexp="[^\\p{Cntrl}]+") String deviceName,
                 @NotNull PermissionProfile requestedProfile) {}
    record Claim(@NotBlank @Pattern(regexp="[0-9a-f-]{36}") String requestId,
                 @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String ticket) {}
    record Refresh(@NotBlank @Pattern(regexp="[0-9a-f-]{36}") String deviceId,
                   @NotBlank @Pattern(regexp="[0-9a-f]{64}") String refreshToken) {}
    private final PairingService pairing;
    private final DeviceCredentialStore credentials;
    @org.springframework.beans.factory.annotation.Value("${devdeck.production:false}") private boolean production;
    private void secure(HttpServletRequest request) {
        if (production && !request.isSecure() || request.getHeader("Origin") != null)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    @PostMapping("/api/v1/pairing/exchange")
    ApiResponse<PairingService.Negotiation> begin(@Valid @RequestBody Begin body, HttpServletRequest request) {
        secure(request);
        return ApiResponse.ok("Windows owner approval required", pairing.begin(body.sessionId(), body.pairingCode(), body.deviceName(), body.requestedProfile(), request.getRemoteAddr()));
    }
    @PostMapping("/api/v1/pairing/claim")
    ApiResponse<Object> claim(@Valid @RequestBody Claim body, HttpServletRequest request) {
        secure(request); return ApiResponse.ok("Pairing state", pairing.claim(body.requestId(), body.ticket(), request.getRemoteAddr()));
    }
    @PostMapping("/api/v1/pairing/refresh")
    ApiResponse<DeviceCredentialStore.Issued> refresh(@Valid @RequestBody Refresh body, HttpServletRequest request) {
        secure(request); pairing.rateLimit(request.getRemoteAddr()); return ApiResponse.ok("Credentials rotated", credentials.refresh(body.deviceId(), body.refreshToken()));
    }
    @PostMapping("/api/v1/pairing/self/revoke")
    ApiResponse<Void> self(java.security.Principal principal) {
        if ("legacy".equals(principal.getName())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        credentials.revoke(principal.getName()); return ApiResponse.ok("Device revoked", null);
    }
}
