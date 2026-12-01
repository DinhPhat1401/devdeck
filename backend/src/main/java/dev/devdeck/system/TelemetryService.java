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
    private final AtomicReference<Telemetry.Snapshot> latest = new AtomicReference<>();

    @Scheduled(fixedRate = 1000)
    void collect() {
        var base = provider.sample();
        var now = java.time.Instant.now();
        Telemetry.HardwareSensors hardware;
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
        var metrics = base.metrics();
        var snapshot = new Telemetry.Snapshot(base.info(), new Telemetry.Metrics(metrics.sampledAt(), metrics.cpuPercent(),
                metrics.memory(), metrics.disks(), metrics.batteries(), metrics.networks(), metrics.uptimeSeconds(),
                Telemetry.Metric.of(hardware)));
        latest.set(snapshot);
        events.publish(snapshot);
    }

    Telemetry.Snapshot latest() {
        var snapshot = latest.get();
        if (snapshot == null || snapshot.metrics().sampledAt().isBefore(java.time.Instant.now().minusSeconds(10)))
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        return snapshot;
    }
}
