package dev.devdeck.system;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class Telemetry {
    private Telemetry() {}

    public record Metric<T>(String status, T value) {
        static <T> Metric<T> of(T value) {
            return new Metric<>(value == null ? "unavailable" : "available", value);
        }
    }
    public record Info(Metric<String> hostname, Metric<String> operatingSystem, Metric<String> cpuModel,
                       Metric<Integer> logicalCores, Metric<Integer> physicalCores) {}
    public record Memory(long totalBytes, long availableBytes) {}
    public record Disk(String mount, long totalBytes, long usedBytes) {}
    public record Battery(String name, Metric<Double> percentage, boolean charging) {}
    public record Network(String name, Metric<Double> receiveBytesPerSecond, Metric<Double> sendBytesPerSecond) {}
    public record Metrics(Instant sampledAt, Metric<Double> cpuPercent, Metric<Memory> memory,
                          Metric<List<Disk>> disks, Metric<List<Battery>> batteries,
                          Metric<List<Network>> networks, Metric<Long> uptimeSeconds,
                          Metric<HardwareSensors> hardwareSensors) {}
    public record SensorReading(String id, String hardwareId, String hardwareName, String hardwareType,
                                String name, String category, String unit, Double value, String availability,
                                Instant sampledAt, String reason) {}
    public record SensorAvailability(String status, String reason, Instant sampledAt) {}
    public record HardwareSensors(Instant sampledAt, List<SensorReading> sensors,
                                  Map<String, SensorAvailability> capabilities) {
        public static HardwareSensors unavailable(Instant sampledAt, String reason) {
            var categories = List.of("cpuTemperature", "gpuTemperature", "gpuUtilization", "gpuMemoryUsage",
                    "cpuFanRpm", "gpuFanRpm", "clockSpeed", "power");
            return new HardwareSensors(sampledAt, List.of(), categories.stream().collect(
                    java.util.stream.Collectors.toUnmodifiableMap(name -> name,
                            name -> new SensorAvailability("unavailable", reason, sampledAt))));
        }
    }
    public record Snapshot(Info info, Metrics metrics) {
        public Map<String, String> capabilities() {
            return Map.ofEntries(Map.entry("hostname", info.hostname.status), Map.entry("operatingSystem", info.operatingSystem.status),
                    Map.entry("cpuModel", info.cpuModel.status), Map.entry("logicalCores", info.logicalCores.status),
                    Map.entry("physicalCores", info.physicalCores.status), Map.entry("cpuPercent", metrics.cpuPercent.status),
                    Map.entry("memory", metrics.memory.status), Map.entry("disks", metrics.disks.status),
                    Map.entry("batteries", metrics.batteries.status), Map.entry("networks", metrics.networks.status),
                    Map.entry("uptimeSeconds", metrics.uptimeSeconds.status),
                    Map.entry("hardwareSensors", metrics.hardwareSensors.status));
        }
    }
}
