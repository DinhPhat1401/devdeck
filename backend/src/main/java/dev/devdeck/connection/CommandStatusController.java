package dev.devdeck.connection;

import dev.devdeck.api.ApiResponse;
import java.util.UUID;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
class CommandStatusController {
    private final IdempotencyStore store;
    private final dev.devdeck.macro.MacroEngine macros;

    @GetMapping("/api/v1/commands/{id}")
    ApiResponse<IdempotencyStore.Status> status(@PathVariable UUID id, @RequestParam String operation,
                                                Authentication authentication) {
        if (Set.of("macro.execute", "workspace.activate", "process.start_managed_process",
                "process.stop_managed_process", "process.check_service_health").contains(operation))
            return ApiResponse.ok("Command status", macros.commandStatus(authentication.getName(), operation, id));
        if (!Set.of("app.launch", "media.command").contains(operation))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported command operation");
        return ApiResponse.ok("Command status", store.status(authentication.getName(), operation, id));
    }
}

