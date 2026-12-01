package dev.devdeck.health;

import dev.devdeck.api.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class HealthController {
    private final HealthService service;

    @GetMapping("/api/v1/health")
    public ApiResponse<HealthService.Health> health() {
        return ApiResponse.ok("Backend is available", service.health());
    }
}
