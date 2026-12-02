package dev.devdeck.system;

import java.util.concurrent.atomic.AtomicReference;
import dev.devdeck.control.WindowsAgentClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@EnableScheduling
@RequiredArgsConstructor
class TelemetryService {
    private final OshiProvider provider;
    private final WindowsAgentClient agent;
    private final TelemetryEvents events;
    private final ResourceModeManager modes;
    private volatile long polls, skipped, lastSampleAt, lastAgentAt, lastAgentAttempt;
    private volatile WindowsAgentClient.SamplingState agentState;
    private Telemetry.HardwareSensors retainedHardware;
    private ResourceModeManager.Mode lastMode;
    @org.springframework.beans.factory.annotation.Value("${devdeck.monitor.active-ms:1000}")
    private int activeMs = 1000;
    @org.springframework.beans.factory.annotation.Value("${devdeck.monitor.eco-ms:3000}")
    private int ecoMs = 3000;

    @Scheduled(fixedDelay = 300)
    void tick() {
        var mode = status().mode();
        long now = System.nanoTime() / 1_000_000;
        boolean changed = mode != lastMode;
        if (changed) {
            lastMode = mode;
            if (inactive(mode)) {
                latest.set(null);
                provider.resetIntervals();
                retainedHardware = null;
            }
        }
        if (changed || !inactive(mode) && now - lastAgentAttempt >= 6000) {
            lastAgentAttempt = now;
            try {
                agentState = agent.sampling(mode.name());
                modes.battery(agentState != null && "BATTERY".equals(agentState.power()));
            } catch (RuntimeException ex) { agentState = null; }
        }
        int interval = mode == ResourceModeManager.Mode.ECO ? Math.max(2500, ecoMs) : Math.max(900, activeMs);
        if (inactive(mode)) return;
        if (changed || now - lastSampleAt >= interval - 100) {
            lastSampleAt = now;
            collect(mode);
        } else skipped++;
    }

    ResourceModeManager.Status status() {
        int eco = events.ecoClients();
        return modes.status(Math.max(0, events.connectedClients() - eco), eco);
    }

    java.util.Map<String, Object> diagnostic() {
        var info = new java.util.LinkedHashMap<String, Object>();
        info.put("resource", status());
        info.put("samples", polls);
        info.put("skippedSchedulerTicks", skipped);
        info.put("lastSample", latest.get() == null ? null : latest.get().metrics().sampledAt());
        info.put("activeMs", Math.max(900, activeMs));
        info.put("ecoMs", Math.max(2500, ecoMs));
        info.put("agent", agentState);
        info.put("backendPid", ProcessHandle.current().pid());
        var runtime = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        if (runtime instanceof com.sun.management.OperatingSystemMXBean os) {
            double load = os.getProcessCpuLoad();
            info.put("backendCpuPercentOfMachine", load < 0 ? null : load * 100);
        }
        var hardware = latest.get();
        var sensors = hardware == null ? null : hardware.metrics().hardwareSensors().value();
        info.put("reportedSensors", sensors == null ? null : sensors.sensors().size());
        info.put("unavailableSensors", sensors == null ? null : sensors.sensors().stream().filter(s -> s.value() == null).count());
        try { info.put("agentRuntime", agent.runtime()); }
        catch (RuntimeException unavailable) { info.put("agentRuntime", null); }
        var memory = java.lang.management.ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        info.put("heapUsedBytes", memory.getUsed());
        info.put("heapCommittedBytes", memory.getCommitted());
        info.put("javaThreads", java.lang.management.ManagementFactory.getThreadMXBean().getThreadCount());
        info.put("uptimeMs", java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime());
        info.put("garbageCollections", java.lang.management.ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(gc -> Math.max(0, gc.getCollectionCount())).sum());
        return info;
    }

    private static boolean inactive(ResourceModeManager.Mode mode) {
        return mode == ResourceModeManager.Mode.STANDBY || mode == ResourceModeManager.Mode.PAUSED;
    }
    private final AtomicReference<Telemetry.Snapshot> latest = new AtomicReference<>();

    void collect(ResourceModeManager.Mode mode) {
        boolean eco = mode == ResourceModeManager.Mode.ECO;
        var base = provider.sample(eco ? 5000 : 1000, eco ? 30000 : 10000, eco ? 60000 : 45000);
        var now = java.time.Instant.now();
        long timestamp = System.nanoTime() / 1_000_000;
        Telemetry.HardwareSensors hardware = retainedHardware;
        if (hardware == null || timestamp - lastAgentAt >= (eco ? 4900 : 1900)) {
        lastAgentAt = timestamp;
        try {
            var response = agent.hardwareSensors();
            if (response == null || response.sampledAt() == null || response.sampledAt().isBefore(now.minusSeconds(10))) {
                hardware = Telemetry.HardwareSensors.unavailable(now, "Windows Agent hardware telemetry is stale.");
            } else {
                var readings = response.sensors() == null ? java.util.List.<Telemetry.SensorReading>of() : response.sensors().stream()
                        .map(sensor -> new Telemetry.SensorReading(sensor.id(), sensor.hardwareId(), sensor.hardwareName(),
                                sensor.hardwareType(), sensor.name(), sensor.category(), sensor.unit(), sensor.value(),
                                sensor.availability(), sensor.sampledAt(), sensor.reason())).toList();
                var capabilities = response.capabilities() == null ? java.util.Map.<String, Telemetry.SensorAvailability>of()
                        : response.capabilities().entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                                java.util.Map.Entry::getKey,
                                entry -> new Telemetry.SensorAvailability(entry.getValue().status(), entry.getValue().reason(), entry.getValue().sampledAt())));
                hardware = new Telemetry.HardwareSensors(response.sampledAt(), readings, capabilities);
            }
        } catch (RuntimeException ex) {
            hardware = Telemetry.HardwareSensors.unavailable(now, "Windows Agent hardware telemetry is unavailable.");
        }
        retainedHardware = hardware;
        }
        var metrics = base.metrics();
        var snapshot = new Telemetry.Snapshot(base.info(), new Telemetry.Metrics(metrics.sampledAt(), metrics.cpuPercent(),
                metrics.memory(), metrics.disks(), metrics.batteries(), metrics.networks(), metrics.uptimeSeconds(),
                Telemetry.Metric.of(hardware)));
        latest.set(snapshot);
        polls++;
        events.publish(snapshot);
    }

    Telemetry.Snapshot freshOrNull() {
        var snapshot = latest.get();
        return inactive(status().mode()) || snapshot == null ||
                snapshot.metrics().sampledAt().isBefore(java.time.Instant.now().minusSeconds(12)) ? null : snapshot;
    }

    Telemetry.Snapshot latest() {
        var snapshot = freshOrNull();
        if (snapshot == null)
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        return snapshot;
    }
}
