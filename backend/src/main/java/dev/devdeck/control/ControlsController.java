package dev.devdeck.control;

import dev.devdeck.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;
import static dev.devdeck.control.WindowsAgentClient.*;

@RestController
@RequestMapping("/api/v1")
@Validated
@RequiredArgsConstructor
class ControlsController {
    private final WindowsAgentClient agent;
    private final dev.devdeck.connection.IdempotencyStore idempotency;
    @GetMapping("/audio")
    ApiResponse<Audio> audio() { return ApiResponse.ok("Playback devices", agent.audio()); }
    @PutMapping("/audio/volume")
    ApiResponse<Audio> volume(@Valid @RequestBody Volume body) { return ApiResponse.ok("Volume verified", agent.volume(body)); }
    @PutMapping("/audio/mute")
    ApiResponse<Audio> mute(@Valid @RequestBody Mute body) { return ApiResponse.ok("Mute verified", agent.mute(body)); }
    @GetMapping("/displays")
    ApiResponse<Panel[]> displays() { return ApiResponse.ok("Connected displays", agent.displays()); }
    @PutMapping("/displays/{id}/brightness")
    ApiResponse<Panel[]> brightness(@PathVariable @Pattern(regexp="[A-F0-9]{24}") String id, @Valid @RequestBody Brightness body) {
        return ApiResponse.ok("Brightness verified", agent.brightness(id, body));
    }
    @GetMapping("/audio/sessions")
    ApiResponse<AudioSessions> audioSessions() { return ApiResponse.ok("Playback application sessions", agent.audioSessions()); }
    @PutMapping("/audio/sessions/{id}/volume")
    ApiResponse<AudioSessions> sessionVolume(@PathVariable @Pattern(regexp="[A-F0-9]{24}") String id,
                                              @Valid @RequestBody SessionVolume body) {
        return ApiResponse.ok("Session volume verified", agent.sessionVolume(id, body));
    }
    @GetMapping("/microphone")
    ApiResponse<Microphone> microphone() { return ApiResponse.ok("Microphone state", agent.microphone()); }
    @PutMapping("/microphone/mute")
    ApiResponse<Microphone> microphoneMute(@Valid @RequestBody MicrophoneMute body) {
        return ApiResponse.ok("Microphone mute verified", agent.microphoneMute(body));
    }
    @GetMapping("/performance")
    ApiResponse<Performance> performance() { return ApiResponse.ok("Performance profile capability", agent.performance()); }
    @PostMapping("/performance/profile")
    ApiResponse<ProfileResult> profile(@Valid @RequestBody Profile body) {
        return ApiResponse.ok("Profile command result", agent.profile(body));
    }
    @GetMapping("/media")
    ApiResponse<MediaState> media() { return ApiResponse.ok("Media capability", agent.media()); }
    @PostMapping("/media/{command}")
    ApiResponse<MediaResult> mediaCommand(@PathVariable @Pattern(regexp="play-pause|next|previous") String command,
                                           @RequestHeader("Idempotency-Key") UUID commandId,
                                           Authentication authentication) {
        var result = idempotency.execute(authentication.getName(), "media.command", commandId, command,
                () -> agent.mediaCommand(command));
        return ApiResponse.ok("Media command result", result);
    }
    @GetMapping("/controls/capabilities")
    ApiResponse<ControlCapabilities> capabilities() { return ApiResponse.ok("Control capabilities", agent.controlCapabilities()); }
}
