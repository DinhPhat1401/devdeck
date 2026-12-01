package dev.devdeck.macro;

import dev.devdeck.api.ApiResponse;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import static dev.devdeck.macro.MacroModel.*;

@RestController
@RequestMapping("/api/v1")
class MacroController {
    private final MacroEngine engine;
    private final ManagedProcesses processes;

    MacroController(MacroEngine engine, ManagedProcesses processes) {
        this.engine = engine;
        this.processes = processes;
    }

    @GetMapping("/macros")
    ApiResponse<List<Definition>> macros() { return ApiResponse.ok("Macros", engine.list(false)); }

    @PostMapping("/macros")
    ResponseEntity<ApiResponse<Definition>> add(@RequestBody Definition definition) {
        requireId(definition.id());
        var created = engine.put(definition.id(), definition, true);
        return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponse<>(true, "Macro created", created, List.of(), 201));
    }

    @PutMapping("/macros/{id}")
    ApiResponse<Definition> edit(@PathVariable String id, @RequestBody Definition definition) {
        return ApiResponse.ok("Macro updated", engine.put(id, definition, false));
    }

    @DeleteMapping("/macros/{id}")
    ApiResponse<Void> remove(@PathVariable String id) {
        engine.remove(id);
        return ApiResponse.ok("Macro deleted", null);
    }

    @PostMapping("/macros/{id}/execute")
    ResponseEntity<ApiResponse<Execution>> execute(@PathVariable String id, @RequestHeader("Idempotency-Key") UUID key, Principal principal) {
        return accepted(engine.start(principal.getName(), id, key, false));
    }

    @GetMapping("/workspaces")
    ApiResponse<List<Definition>> workspaces() { return ApiResponse.ok("Workspaces", engine.list(true)); }

    @PostMapping("/workspaces/{id}/activate")
    ResponseEntity<ApiResponse<Execution>> activate(@PathVariable String id, @RequestHeader("Idempotency-Key") UUID key, Principal principal) {
        return accepted(engine.start(principal.getName(), id, key, true));
    }

    @GetMapping("/executions")
    ApiResponse<List<Execution>> history(Principal principal) {
        return ApiResponse.ok("Execution history", engine.history(principal.getName()));
    }

    @GetMapping("/executions/{id}")
    ApiResponse<Execution> get(@PathVariable UUID id, Principal principal) {
        return ApiResponse.ok("Execution", engine.get(principal.getName(), id));
    }

    @PostMapping("/executions/{id}/cancel")
    ApiResponse<Execution> cancel(@PathVariable UUID id, Principal principal) {
        return ApiResponse.ok("Execution cancellation", engine.cancel(principal.getName(), id));
    }

    @GetMapping("/processes")
    ApiResponse<List<ManagedProcesses.View>> processes() { return ApiResponse.ok("Managed processes", processes.list()); }

    @PostMapping("/processes/{id}/{operation}")
    ResponseEntity<ApiResponse<Execution>> process(@PathVariable String id, @PathVariable String operation,
            @RequestHeader("Idempotency-Key") UUID key, Principal principal) {
        var type = switch (operation) {
            case "start" -> Type.START_MANAGED_PROCESS;
            case "stop" -> Type.STOP_MANAGED_PROCESS;
            case "health" -> Type.CHECK_SERVICE_HEALTH;
            default -> throw invalid("Unknown process operation");
        };
        return accepted(engine.process(principal.getName(), id, key, type));
    }

    private ResponseEntity<ApiResponse<Execution>> accepted(Execution execution) {
        return ResponseEntity.accepted().body(new ApiResponse<>(true, "Execution accepted", execution, List.of(), 202));
    }
}

