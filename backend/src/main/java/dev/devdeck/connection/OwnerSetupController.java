package dev.devdeck.connection;

import dev.devdeck.api.ApiResponse;
import dev.devdeck.apps.AppOwnerService;
import dev.devdeck.system.CapabilityRegistryService;
import dev.devdeck.control.WindowsAgentClient;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class OwnerSetupController {
    record Approval(@NotNull AppOwnerService.Definition application, @NotBlank @Size(max=64) String revision) {}
    private final OwnerAuthorization owner;
    private final AppOwnerService apps;
    private final WindowsAgentClient agent;
    private final CapabilityRegistryService capabilities;
    @GetMapping("/api/v1/local/applications")
    ApiResponse<AppOwnerService.Registry> applications(HttpServletRequest request) { owner.require(request); return ApiResponse.ok("Owner application registry", apps.read()); }
    @GetMapping("/api/v1/local/applications/discover")
    ApiResponse<List<WindowsAgentClient.ApplicationCandidate>> discover(HttpServletRequest request) { owner.require(request); return ApiResponse.ok("Detected applications require explicit local approval", agent.discoverApplications()); }
    @PutMapping("/api/v1/local/applications")
    ApiResponse<AppOwnerService.Registry> approve(@Valid @RequestBody Approval body, HttpServletRequest request) throws IOException {
        owner.require(request);
        try { return ApiResponse.ok("Local application approval persisted", apps.approve(body.application(), body.revision())); }
        catch (IllegalArgumentException ex) { throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid local application definition"); }
    }
    @GetMapping("/api/v1/local/setup/capabilities")
    ApiResponse<CapabilityRegistryService.Registry> capabilities(HttpServletRequest request) { owner.require(request); return ApiResponse.ok("Observed capability registry", capabilities.read(PermissionProfile.FULL_CONTROL)); }
    @PostMapping("/api/v1/local/setup/capabilities/probe")
    ApiResponse<Void> probe(HttpServletRequest request) { owner.require(request); capabilities.probe(); return ApiResponse.ok("Bounded read-only capability detection requested", null); }
}
