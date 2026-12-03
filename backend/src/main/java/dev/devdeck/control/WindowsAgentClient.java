package dev.devdeck.control;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Component
public class WindowsAgentClient {
    public static class AgentOperationException extends ResponseStatusException {
        private final boolean outcomeUnknown;
        public AgentOperationException(HttpStatus status, boolean outcomeUnknown, Throwable cause) {
            super(status, outcomeUnknown ? "Windows Agent command outcome is unknown" : "Windows Agent request was not completed", cause);
            this.outcomeUnknown = outcomeUnknown;
        }
        public boolean outcomeUnknown() { return outcomeUnknown; }
    }
    public record Playback(String id, String name) {}
    public record Audio(List<Playback> devices, String defaultId, Integer volume, Boolean muted) {}
    public record Panel(String id, Integer brightness, boolean writable, int minimum, String kind, String name, String reason) {
        public Panel(String id, Integer brightness, boolean writable, int minimum) {
            this(id, brightness, writable, minimum, "internal", null, null);
        }
    }
    public record Capability(boolean available, String reason, java.time.Instant checkedAt, String status) {
        public Capability(boolean available, String reason, java.time.Instant checkedAt) { this(available, reason, checkedAt, available ? "SUPPORTED" : "TEMPORARILY_UNAVAILABLE"); }
    }
    public record AudioSession(String id, long processId, String processName, String displayName, int volume, boolean muted) {}
    public record AudioSessions(Capability capability, String deviceId, List<AudioSession> sessions) {}
    public record Microphone(Capability capability, Playback defaultDevice, Boolean muted) {}
    public record Performance(Capability capability, String installedVersion, String activeProfile, List<String> supportedProfiles) {}
    public record ProfileResult(String requestedProfile, String status, boolean confirmed, String activeProfile,
                                String installedVersion, String message) {}
    public record MediaResult(String command, String status, boolean confirmed, String message) {}
    public record ControlCapabilities(Capability audioSessions, Capability microphoneMute, Capability mediaControls,
                                      Capability performanceProfiles, Capability externalDisplayBrightness) {}
    public record MediaState(Capability capability) {}
    public record LanInterface(String id, String name, String category, List<String> addresses) {}
    public List<LanInterface> lanInterfaces() {
        try { return client().get().uri("/network/interfaces").retrieve().body(new org.springframework.core.ParameterizedTypeReference<List<LanInterface>>() {}); }
        catch (RestClientException ex) { return List.of(); }
    }
    public record HardwareCapability(String id, String status, String reason, java.time.Instant checkedAt) {}
    public record CapabilityRegistry(int version, boolean probing, List<HardwareCapability> capabilities) {}
    public CapabilityRegistry capabilityRegistry() { return call(HttpMethod.GET, "/capability-registry", null, CapabilityRegistry.class); }
    public record CapabilityProbe(boolean scheduled) {}
    public void probeCapabilities() { call(HttpMethod.POST, "/capability-registry/probe", null, CapabilityProbe.class); }
    public record ApplicationCandidate(String id, String name, String icon, String executable, String status) {}
    public List<ApplicationCandidate> discoverApplications() { return List.of(call(HttpMethod.GET, "/applications/discover", null, ApplicationCandidate[].class)); }
    public record AdbStatus(String state, boolean available, boolean deviceSelected, int devicePort, int hostPort,
                            java.time.Instant checkedAt, String reason) {}
    public record SessionVolume(@NotNull @Min(0) @Max(100) Integer volume) {}
    public record MicrophoneMute(@NotNull Boolean muted) {}
    public record Profile(@NotNull @Pattern(regexp="silent|balanced|turbo") String profile) {}
    public record SensorReading(String id, String hardwareId, String hardwareName, String hardwareType,
                                String name, String category, String unit, Double value, String availability,
                                java.time.Instant sampledAt, String reason) {}
    public record SensorAvailability(String status, String reason, java.time.Instant sampledAt) {}
    public record HardwareSensors(java.time.Instant sampledAt, List<SensorReading> sensors,
                                  java.util.Map<String, SensorAvailability> capabilities) {}
    public record Volume(@NotNull @Min(0) @Max(100) Integer volume) {}
    public record Mute(@NotNull Boolean muted) {}
    public record Brightness(@NotNull @Min(1) @Max(100) Integer brightness) {}
    private final String token;
    private final int port;
    private volatile RestClient client;

    WindowsAgentClient(@Value("${DEVDECK_AGENT_TOKEN:}") String token, @Value("${DEVDECK_AGENT_PORT:8765}") int port) {
        this.token = token;
        this.port = port;
    }

    private RestClient client() {
        var current = client;
        if (current != null) return current;
        synchronized (this) {
            current = client;
            if (current == null) {
                try {
                    var transport = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1))
                            .proxy(HttpClient.Builder.NO_PROXY).followRedirects(HttpClient.Redirect.NEVER).build();
                    var factory = new JdkClientHttpRequestFactory(transport);
                    factory.setReadTimeout(Duration.ofSeconds(3));
                    current = RestClient.builder().requestFactory(factory).baseUrl("http://127.0.0.1:" + port + "/internal")
                            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token).build();
                    client = current;
                } catch (RuntimeException ex) {
                    throw new AgentOperationException(HttpStatus.SERVICE_UNAVAILABLE, false, ex);
                }
            }
        }
        return current;
    }

    private <T> T call(HttpMethod method, String path, Object body, Class<T> type) {
        try {
            var request = client().method(method).uri(path);
            if (body != null) request.contentType(MediaType.APPLICATION_JSON).body(body);
            var result = request.retrieve().body(type);
            if (result == null) throw new AgentOperationException(HttpStatus.BAD_GATEWAY, method != HttpMethod.GET, null);
            return result;
        } catch (RestClientResponseException ex) {
            int code = ex.getStatusCode().value();
            throw new AgentOperationException(switch(code) {
                case 400 -> HttpStatus.BAD_REQUEST;
                case 404 -> HttpStatus.NOT_FOUND;
                case 409 -> HttpStatus.CONFLICT;
                default -> HttpStatus.SERVICE_UNAVAILABLE;
            }, method != HttpMethod.GET && code >= 500, ex);
        } catch (RestClientException ex) {
            boolean beforeDispatch = false;
            for (Throwable cause = ex; cause != null; cause = cause.getCause())
                if (cause instanceof java.net.ConnectException || cause instanceof java.net.http.HttpConnectTimeoutException)
                    beforeDispatch = true;
            throw new AgentOperationException(HttpStatus.SERVICE_UNAVAILABLE, method != HttpMethod.GET && !beforeDispatch, ex);
        }
    }
    public Audio audio() { return call(HttpMethod.GET, "/audio", null, Audio.class); }
    public Audio volume(Volume body) { return call(HttpMethod.PUT, "/audio/volume", body, Audio.class); }
    public Audio mute(Mute body) { return call(HttpMethod.PUT, "/audio/mute", body, Audio.class); }
    public Panel[] displays() { return call(HttpMethod.GET, "/displays", null, Panel[].class); }
    public record RuntimeStatus(long pid, Double cpuPercentOfMachine, long workingSetBytes, long privateBytes,
                                int threads, long uptimeMs) {}
    public RuntimeStatus runtime() { return call(HttpMethod.GET, "/diagnostics", null, RuntimeStatus.class); }
    public record SamplingPolicy(String mode) {}
    public record SamplingState(String mode, String power, String gpuPolicy) {}
    public SamplingState sampling(String mode) { return call(HttpMethod.PUT, "/hardware/sampling", new SamplingPolicy(mode), SamplingState.class); }
    public HardwareSensors hardwareSensors() { return call(HttpMethod.GET, "/hardware/sensors", null, HardwareSensors.class); }
    public Panel[] brightness(String id, Brightness body) { return call(HttpMethod.PUT, "/displays/" + id + "/brightness", body, Panel[].class); }
    public AudioSessions audioSessions() { return call(HttpMethod.GET, "/audio/sessions", null, AudioSessions.class); }
    public AudioSessions sessionVolume(String id, SessionVolume body) { return call(HttpMethod.PUT, "/audio/sessions/" + id + "/volume", body, AudioSessions.class); }
    public Microphone microphone() { return call(HttpMethod.GET, "/microphone", null, Microphone.class); }
    public Microphone microphoneMute(MicrophoneMute body) { return call(HttpMethod.PUT, "/microphone/mute", body, Microphone.class); }
    public Performance performance() { return call(HttpMethod.GET, "/performance", null, Performance.class); }
    public ProfileResult profile(Profile body) { return call(HttpMethod.POST, "/performance/profile", body, ProfileResult.class); }
    public MediaState media() { return call(HttpMethod.GET, "/media", null, MediaState.class); }
    public MediaResult mediaCommand(String command) { return call(HttpMethod.POST, "/media/" + command, null, MediaResult.class); }
    public ControlCapabilities controlCapabilities() { return call(HttpMethod.GET, "/capabilities", null, ControlCapabilities.class); }
    public AdbStatus adbStatus() { return call(HttpMethod.GET, "/adb/status", null, AdbStatus.class); }
}
