package dev.devdeck.system;

import static dev.devdeck.system.Telemetry.*;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor.TickType;

@Component
@Slf4j
class OshiProvider {
    private final SystemInfo system = new SystemInfo();
    private Info info;
    private long infoTime;
    private long[] previousTicks;
    private volatile Boolean batteryPresent;
    Boolean batteryPresent() { return batteryPresent; }
    private Map<String, Counters> previousNetwork = Map.of();
    private record Counters(long time, long received, long sent) {}

    private final Cached<Memory> memoryCache = new Cached<>();
    private final Cached<List<Disk>> diskCache = new Cached<>();
    private final Cached<List<Battery>> batteryCache = new Cached<>();

    void resetIntervals() {
        previousTicks = null;
        previousNetwork = Map.of();
    }

    Snapshot sample(int memoryMs, int batteryMs, int diskMs) {
        var hardware = system.getHardware();
        var os = system.getOperatingSystem();
        long now = System.nanoTime();
        if (info == null || now - infoTime >= 60_000_000_000L) {
            info = new Info(read(() -> known(os.getNetworkParams().getHostName())),
                    read(() -> known(os.toString())), read(() -> known(hardware.getProcessor().getProcessorIdentifier().getName())),
                    read(() -> positive(hardware.getProcessor().getLogicalProcessorCount())),
                    read(() -> positive(hardware.getProcessor().getPhysicalProcessorCount())));
            infoTime = now;
        }
        var cpu = read(() -> {
            long[] ticks = hardware.getProcessor().getSystemCpuLoadTicks();
            Double percent = cpuPercent(previousTicks, ticks);
            previousTicks = ticks;
            return percent;
        });
        var memory = memoryCache.get(now, memoryMs, () -> {
            var ram = hardware.getMemory();
            long total = ram.getTotal(), available = ram.getAvailable();
            return total > 0 && available >= 0 && available <= total ? new Memory(total, available) : null;
        });
        var disks = diskCache.get(now, diskMs, () -> {
            var volumes = new ArrayList<Disk>();
            for (var volume : os.getFileSystem().getFileStores(true)) {
                long total = volume.getTotalSpace(), free = volume.getFreeSpace();
                if (total > 0 && free >= 0 && free <= total)
                    volumes.add(new Disk(volume.getMount(), total, total - free));
            }
            return nonempty(volumes);
        });
        var batteries = batteryCache.get(now, batteryMs, () -> {
            if (com.sun.jna.Platform.isWindows()) return windowsBattery();
            var sources = new ArrayList<Battery>();
            for (var source : hardware.getPowerSources()) {
                double fraction = source.getRemainingCapacityPercent();
                sources.add(new Battery(source.getName(), Metric.of(fraction >= 0 && fraction <= 1
                        ? fraction * 100 : null), source.isCharging()));
            }
            return nonempty(sources);
        });
        var networks = read(this::networks);
        var uptime = read(() -> {
            long seconds = os.getSystemUptime();
            return seconds > 0 ? seconds : null;
        });
        return new Snapshot(info, new Metrics(Instant.now(), cpu, memory, disks, batteries, networks, uptime,
                Metric.of(null)));
    }

    // OSHI's Windows PowerSource can synthesize a full "System Battery" when
    // none exists. Read the presence bit and capacities through its native binding.
    private List<Battery> windowsBattery() {
        try (var state = new oshi.jna.platform.windows.PowrProf.SystemBatteryState()) {
            int result = oshi.jna.platform.windows.PowrProf.INSTANCE.CallNtPowerInformation(
                    com.sun.jna.platform.win32.PowrProf.POWER_INFORMATION_LEVEL.SystemBatteryState,
                    null, 0, state.getPointer(), state.size());
            if (result != 0) { batteryPresent = null; return null; }
            state.read();
            batteryPresent = state.batteryPresent != 0;
            if (!batteryPresent) return null;
            Double percentage = state.maxCapacity > 0 && state.remainingCapacity >= 0
                    && state.remainingCapacity <= state.maxCapacity
                    ? 100.0 * state.remainingCapacity / state.maxCapacity : null;
            return List.of(new Battery("System Battery", Metric.of(percentage), state.charging != 0));
        }
    }

    private List<Network> networks() {
        var next = new HashMap<String, Counters>();
        var interfaces = new ArrayList<Network>();
        for (var nic : system.getHardware().getNetworkIFs()) {
            String key = nic.getIndex() + "/" + nic.getName() + "/" + nic.getMacaddr();
            Double received = null, sent = null;
            if (nic.updateAttributes()) {
                var current = new Counters(System.nanoTime(), nic.getBytesRecv(), nic.getBytesSent());
                next.put(key, current);
                var old = previousNetwork.get(key);
                if (old != null) {
                    long elapsed = current.time - old.time;
                    received = rate(old.received, current.received, elapsed);
                    sent = rate(old.sent, current.sent, elapsed);
                }
            }
            interfaces.add(new Network(nic.getName(), Metric.of(received), Metric.of(sent)));
        }
        previousNetwork = next;
        return nonempty(interfaces);
    }

    static Double rate(long old, long current, long nanos) {
        return old < 0 || current < old || nanos <= 0 ? null : (current - old) * 1e9 / nanos;
    }

    static Double cpuPercent(long[] old, long[] current) {
        if (old == null || old.length != current.length || current.length != TickType.values().length) return null;
        long total = 0, idle = 0;
        for (int i = 0; i < old.length; i++) {
            if (old[i] < 0 || current[i] < old[i]) return null;
            long delta = current[i] - old[i];
            total += delta;
            if (i == TickType.IDLE.getIndex() || i == TickType.IOWAIT.getIndex()) idle += delta;
        }
        return total > 0 ? 100.0 * (total - idle) / total : null;
    }

    private static String known(String s) { return s == null || s.isBlank() || s.equalsIgnoreCase("unknown") ? null : s; }
    private static Integer positive(int n) { return n > 0 ? n : null; }
    private static <T> List<T> nonempty(List<T> values) { return values.isEmpty() ? null : List.copyOf(values); }

    private static final class Cached<T> {
        private Metric<T> metric;
        private long at;
        Metric<T> get(long now, int intervalMs, Supplier<T> query) {
            if (metric == null || now - at >= intervalMs * 1_000_000L) {
                metric = read(query);
                at = now;
            }
            return metric;
        }
    }

    private static <T> Metric<T> read(Supplier<T> query) {
        try {
            return Metric.of(query.get());
        } catch (RuntimeException | LinkageError ex) {
            log.debug("OSHI reading unavailable", ex);
            return Metric.of(null);
        }
    }
}
