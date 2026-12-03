package dev.devdeck.system;

import dev.devdeck.control.WindowsAgentClient;
import dev.devdeck.connection.PermissionProfile;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CapabilityRegistryService {
    public record Capability(String id, String status, String reason, Instant checkedAt, String hardwareStatus) {}
    public record Registry(int version, List<Capability> capabilities) {}
    private final TelemetryService telemetry;
    private final OshiProvider provider;
    private final WindowsAgentClient agent;
    private final ResourceModeManager modes;
    private static final Set<String> STATES = Set.of("SUPPORTED", "UNSUPPORTED", "TEMPORARILY_UNAVAILABLE", "PERMISSION_REQUIRED", "DISABLED_BY_CONFIGURATION", "UNKNOWN");
    public Registry read(PermissionProfile profile) {
        var result = new ArrayList<Capability>();
        var current = telemetry.freshOrNull(); var now = Instant.now();
        if (current == null) {
            for (String id : List.of("telemetry.cpu", "telemetry.memory", "telemetry.disks", "telemetry.network", "telemetry.battery"))
                result.add(new Capability(id, "UNKNOWN", "No fresh shared telemetry snapshot; monitoring may be paused or starting.", now, "UNKNOWN"));
        } else {
            var metrics = current.metrics();
            result.add(metric("telemetry.cpu", metrics.cpuPercent(), metrics.sampledAt()));
            result.add(metric("telemetry.memory", metrics.memory(), metrics.sampledAt()));
            result.add(metric("telemetry.disks", metrics.disks(), metrics.sampledAt()));
            result.add(metric("telemetry.network", metrics.networks(), metrics.sampledAt()));
            result.add(Boolean.FALSE.equals(provider.batteryPresent()) ? new Capability("telemetry.battery", "UNSUPPORTED", "Windows reports no system battery; this is normal on a desktop.", metrics.sampledAt(), "UNSUPPORTED") : metric("telemetry.battery", metrics.batteries(), metrics.sampledAt()));
        }
        try {
            var registry = agent.capabilityRegistry();
            if (registry != null && registry.capabilities() != null) for (var item : registry.capabilities()) {
                String status = STATES.contains(item.status()) ? item.status() : "UNKNOWN";
                boolean control = !item.id().startsWith("sensor.");
                PermissionProfile needed = item.id().startsWith("performance.") ? PermissionProfile.FULL_CONTROL : PermissionProfile.BASIC_CONTROL;
                boolean denied = control && (profile == null || profile.ordinal() < needed.ordinal());
                result.add(new Capability(item.id(), denied && !"UNSUPPORTED".equals(status) ? "PERMISSION_REQUIRED" : status,
                        denied && !"UNSUPPORTED".equals(status) ? "The owner must assign " + needed + " for this action." : item.reason(), item.checkedAt(), status));
            }
        } catch (RuntimeException ex) {
            result.add(new Capability("agent.connection", "TEMPORARILY_UNAVAILABLE", "Windows Agent is unavailable; backend monitoring remains independent.", now, "TEMPORARILY_UNAVAILABLE"));
        }
        return new Registry(1, List.copyOf(result));
    }
    static Capability metric(String id, Telemetry.Metric<?> metric, Instant at) {
        boolean available = metric != null && metric.value() != null && "available".equals(metric.status());
        return new Capability(id, available ? "SUPPORTED" : "TEMPORARILY_UNAVAILABLE", available ? "A real shared sample is available; measured zero remains a valid reading." : "This sample is unavailable; no default value was substituted.", at, available ? "SUPPORTED" : "TEMPORARILY_UNAVAILABLE");
    }
    public void probe() { modes.heartbeat("owner-setup", "LOOPBACK"); agent.probeCapabilities(); }
}
