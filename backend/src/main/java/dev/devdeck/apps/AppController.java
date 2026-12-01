package dev.devdeck.apps;

import dev.devdeck.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Pattern;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/apps")
@RequiredArgsConstructor
class AppController {
    private final AppService service;
    private final dev.devdeck.connection.IdempotencyStore idempotency;

    @GetMapping
    ApiResponse<List<RegisteredApp.Summary>> list() {
        return ApiResponse.ok("Configured applications", service.list());
    }

    @PostMapping("/{id}/launch")
    ApiResponse<Void> launch(@PathVariable @Pattern(regexp = RegisteredApp.ID) String id,
                             @RequestHeader("Idempotency-Key") UUID commandId,
                             HttpServletRequest request, Authentication authentication) throws IOException {
        if (request.getQueryString() != null || request.getContentLengthLong() > 0
                || request.getHeader("Transfer-Encoding") != null || request.getInputStream().read() != -1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        idempotency.execute(authentication.getName(), "app.launch", commandId, id, () -> { service.launch(id); return Boolean.TRUE; });
        return ApiResponse.ok("Launch dispatched", null);
    }
}
