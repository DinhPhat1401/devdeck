package dev.devdeck.macro;

import dev.devdeck.apps.AppService;
import dev.devdeck.control.WindowsAgentClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static dev.devdeck.macro.MacroModel.*;

@Component
class MacroActions {
    private final AppService apps;
    private final WindowsAgentClient agent;
    private final ManagedProcesses processes;

    MacroActions(AppService apps, WindowsAgentClient agent, ManagedProcesses processes) {
        this.apps = apps;
        this.agent = agent;
        this.processes = processes;
    }

    StepResult run(Step step) throws Exception {
        String message;
        boolean confirmed = true;
        switch (step.type()) {
            case LAUNCH_APP, OPEN_URL -> {
                apps.launch(step.string("targetId"), step.type() == Type.OPEN_URL);
                message = "Launch dispatched";
                confirmed = false;
            }
            case SET_VOLUME -> {
                int value = step.number("value");
                var state = agent.audio();
                require(state != null && state.defaultId() != null);
                var result = agent.volume(new WindowsAgentClient.Volume(value));
                verify(result != null && java.util.Objects.equals(result.volume(), value));
                message = "Volume verified";
            }
            case SET_APP_VOLUME -> {
                var id = step.string("targetId");
                int value = step.number("value");
                var sessions = agent.audioSessions();
                require(sessions.capability().available() && sessions.sessions().stream().anyMatch(s -> s.id().equals(id)));
                var result = agent.sessionVolume(id, new WindowsAgentClient.SessionVolume(value));
                verify(result != null && result.sessions().stream().anyMatch(s -> s.id().equals(id) && s.volume() == value));
                message = "Session volume verified";
            }
            case SET_BRIGHTNESS -> {
                var id = step.string("targetId");
                int value = step.number("value");
                require(java.util.Arrays.stream(agent.displays()).anyMatch(d -> d.id().equals(id) && d.writable() && value >= d.minimum()));
                verify(java.util.Arrays.stream(agent.brightness(id, new WindowsAgentClient.Brightness(value)))
                        .anyMatch(d -> d.id().equals(id) && java.util.Objects.equals(d.brightness(), value)));
                message = "Brightness verified";
            }
            case SET_MICROPHONE_MUTE -> {
                boolean muted = step.parameters().get("muted").booleanValue();
                require(agent.microphone().capability().available());
                var result = agent.microphoneMute(new WindowsAgentClient.MicrophoneMute(muted));
                verify(result != null && java.util.Objects.equals(result.muted(), muted));
                message = "Microphone mute verified";
            }
            case SET_PERFORMANCE_PROFILE -> {
                var profile = step.string("profile");
                var state = agent.performance();
                require(state.capability().available() && state.supportedProfiles().contains(profile));
                var result = agent.profile(new WindowsAgentClient.Profile(profile));
                confirmed = result.confirmed();
                message = confirmed ? "Profile verified" : "Profile command sent";
            }
            case MEDIA_PLAY_PAUSE, MEDIA_NEXT, MEDIA_PREVIOUS -> {
                require(agent.media().capability().available());
                var command = switch (step.type()) {
                    case MEDIA_PLAY_PAUSE -> "play-pause";
                    case MEDIA_NEXT -> "next";
                    default -> "previous";
                };
                var result = agent.mediaCommand(command);
                confirmed = result.confirmed();
                message = confirmed ? "Media command verified" : "Media command sent";
            }
            case DELAY -> {
                Thread.sleep(step.number("milliseconds"));
                message = "Delay elapsed";
            }
            case START_MANAGED_PROCESS -> message = processes.start(step.string("targetId"));
            case STOP_MANAGED_PROCESS -> message = processes.stop(step.string("targetId"));
            case CHECK_SERVICE_HEALTH -> message = processes.checkHealth(step.string("targetId"));
            default -> throw new IllegalStateException("Unsupported action");
        }
        return new StepResult(step.id(), confirmed ? "COMPLETED" : "SENT", message);
    }

    private static void require(boolean available) {
        if (!available) throw new ResponseStatusException(HttpStatus.CONFLICT, "Capability unavailable or state could not be verified");
    }

    private static void verify(boolean verified) {
        if (!verified) throw new WindowsAgentClient.AgentOperationException(HttpStatus.SERVICE_UNAVAILABLE, true, null);
    }
}
