package dev.devdeck.system;

import dev.devdeck.api.ApiResponse;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/system")
@RequiredArgsConstructor
class SystemController {
    private final TelemetryService service;
    private final CapabilityRegistryService registry;
    private final TelemetryEvents events;
    private final ResourceModeManager modes;
    private final dev.devdeck.connection.DeviceCredentialStore credentials;

    @GetMapping("/capability-registry")
    ApiResponse<CapabilityRegistryService.Registry> registry(java.security.Principal principal) {
        modes.heartbeat(principal.getName(), null);
        return ApiResponse.ok("Hardware capability registry", registry.read(credentials.profile(principal.getName())));
    }

    @GetMapping("/info")
    ApiResponse<Telemetry.Info> info(java.security.Principal principal) { modes.heartbeat(principal.getName(), null); return ApiResponse.ok("System information", service.latest().info()); }

    @GetMapping("/metrics")
    ApiResponse<Telemetry.Metrics> metrics(java.security.Principal principal) { modes.heartbeat(principal.getName(), null); return ApiResponse.ok("System metrics", service.latest().metrics()); }

    @GetMapping("/capabilities")
    ApiResponse<Map<String, String>> capabilities() {
        return ApiResponse.ok("Telemetry availability", service.latest().capabilities());
    }

    @GetMapping("/diagnostics")
    ApiResponse<java.util.Map<String, Object>> diagnostics() {
        return ApiResponse.ok("Telemetry diagnostics", service.diagnostic());
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter events(@RequestHeader(value = "Last-Event-ID", required = false) String lastEventId,
                      @RequestParam(defaultValue = "active") String demand, java.security.Principal principal,
                      jakarta.servlet.http.HttpServletRequest request) {
        // Reconnection deliberately replays the latest full snapshot rather than retaining an unbounded event log.
        if (lastEventId != null && !lastEventId.isBlank() && !lastEventId.matches("[0-9]{1,20}"))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        if (!"active".equals(demand) && !"eco".equals(demand))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        modes.heartbeat(principal.getName(), null);
        var emitter = credentials.whileAuthorized(principal.getName(),
                () -> events.connect(service.freshOrNull(), "eco".equals(demand), principal.getName(), (java.time.Instant) request.getAttribute("devdeck.accessExpiry")));
        request.setAttribute(TelemetryEvents.AUTHENTICATED_STREAM_ATTRIBUTE, Boolean.TRUE);
        return emitter;
    }
}
