package dev.devdeck.dashboard;

import com.fasterxml.jackson.databind.JsonNode;
import dev.devdeck.api.ApiResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/dashboard")
class DashboardController {
    private final DashboardRepository repository;

    DashboardController(DashboardRepository repository) { this.repository = repository; }

    @GetMapping
    ApiResponse<DashboardLayout> get() { return ApiResponse.ok("Dashboard layout", repository.load()); }

    @PutMapping
    ApiResponse<DashboardLayout> put(@RequestBody JsonNode layout) {
        return ApiResponse.ok("Dashboard saved", repository.save(layout));
    }
}
