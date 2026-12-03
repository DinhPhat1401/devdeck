using LibreHardwareMonitor.Hardware;
using Microsoft.Extensions.Hosting;

public sealed record SensorReading(
    string Id,
    string HardwareId,
    string HardwareName,
    string HardwareType,
    string Name,
    string Category,
    string Unit,
    double? Value,
    string Availability,
    DateTimeOffset SampledAt,
    string? Reason);

public sealed record SensorAvailability(string Status, string? Reason, DateTimeOffset SampledAt) { public string CapabilityStatus { get; init; } = "UNKNOWN"; }

public sealed record HardwareSensorsSnapshot(
    DateTimeOffset SampledAt,
    SensorReading[] Sensors,
    IReadOnlyDictionary<string, SensorAvailability> Capabilities);

public interface IHardwareTelemetryProvider
{
    HardwareSensorsSnapshot Sample();
    void Configure(bool gpuEnabled) { }
    void Suspend() { }
}

public sealed class HardwareTelemetryStore
{
    private HardwareSensorsSnapshot _latest = HardwareSnapshotUnavailable.Create(
        DateTimeOffset.UtcNow, "Sensor sampling has not started.");

    public HardwareSensorsSnapshot Latest => Volatile.Read(ref _latest);
    public void Publish(HardwareSensorsSnapshot snapshot) => Volatile.Write(ref _latest, snapshot);
}

public sealed class HardwareTelemetryCollector(
    IHardwareTelemetryProvider provider,
    HardwareTelemetryStore store,
    HardwareDemand demand,
    ILogger<HardwareTelemetryCollector> logger) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(TimeSpan.FromMilliseconds(500));
        var previous = HardwareDemand.ResourceMode.STANDBY;
        long sampled = 0;
        do
        {
            try
            {
                var mode = demand.Mode;
                if (mode is HardwareDemand.ResourceMode.STANDBY or HardwareDemand.ResourceMode.PAUSED)
                {
                    if (previous != mode)
                    {
                        provider.Suspend();
                        store.Publish(HardwareSnapshotUnavailable.Create(DateTimeOffset.UtcNow, "Hardware monitoring suspended."));
                    }
                }
                else
                {
                    long now = Environment.TickCount64;
                    if (mode != previous || now - sampled >= (mode == HardwareDemand.ResourceMode.ECO ? 4900 : 1900))
                    {
                        provider.Configure(demand.GpuEnabled(mode));
                        store.Publish(provider.Sample());
                        sampled = now;
                    }
                }
                previous = mode;
            }
            catch (Exception ex)
            {
                logger.LogWarning("Hardware sensor sampling failed: {ExceptionType}", ex.GetType().Name);
                store.Publish(HardwareSnapshotUnavailable.Create(DateTimeOffset.UtcNow, "Sensor sampling failed."));
            }
        } while (await timer.WaitForNextTickAsync(stoppingToken));
    }
}

internal static class HardwareSnapshotUnavailable
{
    internal static HardwareSensorsSnapshot Create(DateTimeOffset sampledAt, string reason, string capabilityStatus = "UNKNOWN") => new(
        sampledAt,
        [],
        HardwareFeature.All.ToDictionary(
            feature => feature,
            _ => new SensorAvailability("unavailable", reason, sampledAt) { CapabilityStatus = capabilityStatus }));
}

[System.Runtime.Versioning.SupportedOSPlatform("windows")]
public sealed class LibreHardwareMonitorProvider : IHardwareTelemetryProvider, IDisposable
{
    private readonly object _gate = new();
    private bool _pollGpus;
    private readonly bool _pollMotherboard;
    private readonly Computer _computer;
    private bool _opened;
    private string? _initializationFailure;
    private string _failureStatus = "UNKNOWN";

    public LibreHardwareMonitorProvider()
    {
        _pollGpus = false;
        // Mainboard/EC sensors may require privileged low-level access. Keep these off unless
        // the operator explicitly opts in; the Agent itself is never elevated by this setting.
        _pollMotherboard = ReadFlag("DEVDECK_POLL_MOTHERBOARD_SENSORS", false);
        _computer = new Computer
        {
            IsCpuEnabled = true,
            IsGpuEnabled = _pollGpus,
            IsMotherboardEnabled = _pollMotherboard
        };
    }

    public HardwareSensorsSnapshot Sample()
    {
        lock (_gate)
        {
            var sampledAt = DateTimeOffset.UtcNow;
            try
            {
                if (!_opened && _initializationFailure is null)
                {
                    _computer.Open();
                    _opened = true;
                }

                if (!_opened)
                    return HardwareSnapshotUnavailable.Create(sampledAt, _initializationFailure ?? "Hardware monitoring is unavailable.", _failureStatus);

                var sensors = new List<SensorReading>();
                foreach (var hardware in _computer.Hardware)
                    ReadHardware(hardware, sensors, sampledAt);

                var capabilities = HardwareFeature.All.ToDictionary(
                    feature => feature,
                    feature => Describe(feature, sensors, sampledAt));
                return new HardwareSensorsSnapshot(sampledAt, sensors.ToArray(), capabilities);
            }
            catch (Exception ex) when (IsSensorAccessFailure(ex))
            {
                _failureStatus = IsAccessDenied(ex) ? "PERMISSION_REQUIRED" : "TEMPORARILY_UNAVAILABLE";
                _initializationFailure = IsAccessDenied(ex)
                    ? "Access to one or more hardware sensors was denied at the current user privilege level."
                    : "Hardware monitoring is unavailable on this system.";
                return HardwareSnapshotUnavailable.Create(sampledAt, _initializationFailure, _failureStatus);
            }
        }
    }

    private void ReadHardware(IHardware hardware, ICollection<SensorReading> readings, DateTimeOffset sampledAt)
    {
        try
        {
            hardware.Update();
            foreach (var sensor in hardware.Sensors)
            {
                var category = HardwareFeature.Category(hardware.HardwareType, sensor.SensorType, sensor.Name);
                if (category is null) continue;
                var value = sensor.Value;
                var reason = value.HasValue ? null : "Sensor did not provide a value in the latest sample.";
                readings.Add(new SensorReading(
                    sensor.Identifier.ToString(), hardware.Identifier.ToString(), hardware.Name,
                    hardware.HardwareType.ToString(), sensor.Name, category,
                    HardwareFeature.Unit(sensor.SensorType), value.HasValue ? value.Value : null,
                    value.HasValue ? "available" : "unavailable", sampledAt, reason));
            }
        }
        catch (Exception ex) when (IsSensorAccessFailure(ex))
        {
            var reason = IsAccessDenied(ex)
                ? "Access denied at the current user privilege level."
                : "This hardware could not be sampled.";
            foreach (var sensor in hardware.Sensors)
            {
                var category = HardwareFeature.Category(hardware.HardwareType, sensor.SensorType, sensor.Name);
                if (category is null) continue;
                readings.Add(new SensorReading(sensor.Identifier.ToString(), hardware.Identifier.ToString(), hardware.Name,
                    hardware.HardwareType.ToString(), sensor.Name, category, HardwareFeature.Unit(sensor.SensorType),
                    null, "unavailable", sampledAt, reason));
            }
        }

        foreach (var child in hardware.SubHardware)
            ReadHardware(child, readings, sampledAt);
    }

    private SensorAvailability Describe(string feature, IReadOnlyCollection<SensorReading> sensors, DateTimeOffset sampledAt)
    {
        if (feature.StartsWith("gpu", StringComparison.Ordinal) && !_pollGpus)
            return new("disabled", "GPU sampling is disabled by policy; GPU sleep state is unknown.", sampledAt);
        if ((feature == "cpuFanRpm" || feature == "cpuTemperature") && !_pollMotherboard &&
            !sensors.Any(sensor => sensor.Category == feature))
            return new("unavailable", "No compatible CPU sensor was reported. Mainboard/EC sensor polling is opt-in because it may require additional privileges.", sampledAt);

        var matching = sensors.Where(sensor => sensor.Category == feature).ToArray();
        if (matching.Length == 0)
            return new("unavailable", "No compatible sensor was reported by this hardware or driver.", sampledAt);
        if (matching.Any(sensor => sensor.Value.HasValue)) return new("available", null, sampledAt);
        return new("unavailable", matching.Select(sensor => sensor.Reason).FirstOrDefault(reason => reason is not null)
            ?? "Compatible sensors did not report a value.", sampledAt);
    }

    private static bool ReadFlag(string name, bool defaultValue) =>
        bool.TryParse(Environment.GetEnvironmentVariable(name), out var value) ? value : defaultValue;

    private static bool IsSensorAccessFailure(Exception ex) => ex is not OutOfMemoryException;

    private static bool IsAccessDenied(Exception ex) => ex is UnauthorizedAccessException ||
        ex.HResult is unchecked((int)0x80070005) or 5;

    public void Configure(bool gpuEnabled)
    {
        lock (_gate)
        {
            if (_pollGpus == gpuEnabled) return;
            _computer.IsGpuEnabled = gpuEnabled;
            _pollGpus = gpuEnabled;
        }
    }

    public void Suspend()
    {
        lock (_gate)
        {
            if (_opened) _computer.Close();
            _opened = false;
            _computer.IsGpuEnabled = false;
            _pollGpus = false;
            _initializationFailure = null;
        }
    }

    public void Dispose()
    {
        lock (_gate)
        {
            if (_opened) _computer.Close();
        }
    }
}

internal static class HardwareFeature
{
    internal static readonly string[] All = [
        "cpuTemperature", "gpuTemperature", "gpuUtilization", "gpuMemoryUsage",
        "cpuFanRpm", "gpuFanRpm", "clockSpeed", "power"
    ];

    internal static string? Category(HardwareType hardware, SensorType sensor, string name)
    {
        var gpu = hardware is HardwareType.GpuAmd or HardwareType.GpuNvidia or HardwareType.GpuIntel;
        var cpu = hardware == HardwareType.Cpu;
        return sensor switch
        {
            SensorType.Temperature when gpu => "gpuTemperature",
            SensorType.Temperature when cpu => "cpuTemperature",
            SensorType.Load when gpu => "gpuUtilization",
            SensorType.Data or SensorType.SmallData when gpu &&
                (name.Contains("memory", StringComparison.OrdinalIgnoreCase) || name.Contains("vram", StringComparison.OrdinalIgnoreCase))
                && name.Contains("used", StringComparison.OrdinalIgnoreCase) => "gpuMemoryUsage",
            SensorType.Fan when gpu => "gpuFanRpm",
            SensorType.Fan when cpu || hardware == HardwareType.Motherboard => "cpuFanRpm",
            SensorType.Clock when gpu || cpu => "clockSpeed",
            SensorType.Power when gpu || cpu => "power",
            _ => null
        };
    }

    internal static string Unit(SensorType sensor) => sensor switch
    {
        SensorType.Temperature => "°C",
        SensorType.Load or SensorType.Control or SensorType.Level or SensorType.Humidity => "%",
        SensorType.Fan => "RPM",
        SensorType.Clock => "MHz",
        SensorType.Power => "W",
        SensorType.Data => "GiB",
        SensorType.SmallData => "MiB",
        _ => string.Empty
    };
}
