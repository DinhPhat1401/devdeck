package dev.devdeck.connection;

import dev.devdeck.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
class PairingController {
    record ExchangeRequest(@NotBlank @Size(min = 24, max = 128) String pairingCode) {}
    record PairingData(String deviceId, String token, String serverId, String serverName) {}

    private final PairingService pairing;
    @org.springframework.beans.factory.annotation.Value("${devdeck.production:false}") private boolean production;
    private final DeviceCredentialStore credentials;

    @PostMapping("/api/v1/pairing/exchange")
    ApiResponse<PairingData> exchange(@Valid @RequestBody ExchangeRequest body, HttpServletRequest request) {
        if (production && !request.isSecure())
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        var result = pairing.exchange(body.pairingCode(), request.getRemoteAddr());
        return ApiResponse.ok("Device paired", new PairingData(result.deviceId(), result.token(), result.serverId(), result.serverName()));
    }

    @GetMapping("/api/v1/pairing/devices")
    ApiResponse<List<DeviceCredentialStore.Summary>> devices() {
        return ApiResponse.ok("Paired devices", credentials.list());
    }

    @PostMapping("/api/v1/pairing/devices/{id}/revoke")
    ApiResponse<Void> revoke(@PathVariable String id) {
        if (!credentials.revoke(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Paired device not found");
        return ApiResponse.ok("Device revoked", null);
    }
}
