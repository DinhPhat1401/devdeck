package dev.devdeck.macro;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class MacroModel {
    enum Type {
        LAUNCH_APP, OPEN_URL, SET_VOLUME, SET_APP_VOLUME, SET_BRIGHTNESS, SET_MICROPHONE_MUTE,
        SET_PERFORMANCE_PROFILE, MEDIA_PLAY_PAUSE, MEDIA_NEXT, MEDIA_PREVIOUS, DELAY,
        START_MANAGED_PROCESS, STOP_MANAGED_PROCESS, CHECK_SERVICE_HEALTH
    }

    enum State { PENDING, RUNNING, COMPLETED, PARTIALLY_COMPLETED, FAILED, CANCELLED, UNKNOWN }

    record Step(String id, Type type, JsonNode parameters, int timeoutMs, boolean continueOnError) {
        void validate() {
            requireId(id);
            if (type == null || parameters == null || !parameters.isObject() || timeoutMs < 100 || timeoutMs > 30_000)
                throw invalid("Invalid step type, parameters or timeout");
            switch (type) {
                case LAUNCH_APP, OPEN_URL, START_MANAGED_PROCESS, STOP_MANAGED_PROCESS, CHECK_SERVICE_HEALTH -> {
                    fields(1);
                    requireId(string("targetId"));
                }
                case SET_VOLUME -> { fields(1); number("value", 0, 100); }
                case SET_APP_VOLUME, SET_BRIGHTNESS -> {
                    fields(2);
                    if (!string("targetId").matches("[A-Fa-f0-9]{24}")) throw invalid("Invalid device target ID");
                    number("value", type == Type.SET_BRIGHTNESS ? 1 : 0, 100);
                }
                case SET_MICROPHONE_MUTE -> {
                    fields(1);
                    if (!parameters.path("muted").isBoolean()) throw invalid("Expected boolean muted");
                }
                case SET_PERFORMANCE_PROFILE -> {
                    fields(1);
                    if (!string("profile").matches("silent|balanced|turbo")) throw invalid("Invalid profile");
                }
                case DELAY -> { fields(1); number("milliseconds", 0, timeoutMs); }
                default -> fields(0);
            }
        }

        private void fields(int count) {
            if (parameters.size() != count) throw invalid("Unexpected step parameters");
        }

        String string(String key) {
            var value = parameters.path(key);
            if (!value.isTextual()) throw invalid("Expected text parameter " + key);
            return value.textValue();
        }

        int number(String key, int min, int max) {
            var value = parameters.path(key);
            if (!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < min || value.intValue() > max)
                throw invalid("Out-of-range parameter " + key);
            return value.intValue();
        }

        int number(String key) { return parameters.get(key).intValue(); }
    }

    record Definition(String id, String name, int timeoutMs, List<Step> steps) {
        Definition validated() {
            requireId(id);
            if (name == null || name.isBlank() || name.length() > 80 || timeoutMs < 100 || timeoutMs > 300_000
                    || steps == null || steps.isEmpty() || steps.size() > 30) throw invalid("Invalid macro definition");
            var ids = new java.util.HashSet<String>();
            for (Step step : steps) {
                if (step == null) throw invalid("Expected a step");
                step.validate();
                if (!ids.add(step.id())) throw invalid("Step IDs must be unique within a macro");
            }
            return new Definition(id, name, timeoutMs, List.copyOf(steps));
        }
    }

    record StepResult(String id, String status, String message) {}
    record Execution(UUID id, String targetId, State state, int currentStep, int totalSteps, int progress,
                     List<StepResult> results, String message, Instant updatedAt) {}
    record Entry(String owner, String operation, Execution execution) {}
    record Data(Map<String, Definition> macros, Map<UUID, Entry> executions) {}

    static void requireId(String id) {
        if (id == null || !id.matches("[a-z0-9][a-z0-9_-]{0,63}")) throw invalid("Invalid identifier");
    }

    static ResponseStatusException invalid(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    private MacroModel() {}
}
