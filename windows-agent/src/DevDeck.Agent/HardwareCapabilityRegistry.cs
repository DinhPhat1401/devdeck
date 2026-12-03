using System.Collections.Concurrent;

public enum CapabilityState { SUPPORTED, UNSUPPORTED, TEMPORARILY_UNAVAILABLE, PERMISSION_REQUIRED, DISABLED_BY_CONFIGURATION, UNKNOWN }
public sealed record HardwareCapability(string Id, string Status, string Reason, DateTimeOffset CheckedAt);

/// <summary>Observations from existing provider reads plus the existing sensor cache; GET never probes hardware.</summary>
public sealed class HardwareCapabilityRegistry(HardwareTelemetryStore sensors, HardwareDemand demand, IConfiguration configuration) {
    private readonly ConcurrentDictionary<string, HardwareCapability> _observed = new();
    private int _probing;
    private long _lastProbe;
    private static readonly string[] Controls = ["audio.master", "audio.sessions", "audio.microphone", "media.transport", "display.internal.brightness", "display.external.brightness", "performance.asus.profile"];
    public bool Probing => Volatile.Read(ref _probing) != 0;
    public void Set(string id, CapabilityState status, string reason) => _observed[id] = new(id, status.ToString(), reason, DateTimeOffset.UtcNow);
    public T Read<T>(string id, Func<T> action, Func<T, (CapabilityState State, string Reason)> describe) {
        try { var result = action(); var state = describe(result); Set(id, state.State, state.Reason); return result; }
        catch (Exception ex) { Set(id, Error(ex), "The provider could not be read at the current hardware/session privilege level."); throw; }
    }
    public static CapabilityState Error(Exception ex) => ex switch {
        UnauthorizedAccessException => CapabilityState.PERMISSION_REQUIRED,
        System.Management.ManagementException management when OperatingSystem.IsWindows() && management.ErrorCode == System.Management.ManagementStatus.AccessDenied => CapabilityState.PERMISSION_REQUIRED,
        System.Runtime.InteropServices.COMException com when com.HResult == unchecked((int)0x80070005) => CapabilityState.PERMISSION_REQUIRED,
        NotSupportedException => CapabilityState.UNSUPPORTED,
        IOException or InvalidOperationException => CapabilityState.TEMPORARILY_UNAVAILABLE,
        _ => CapabilityState.UNKNOWN
    };
    public AudioState Audio(IAudioProvider provider) => Read("audio.master", provider.Read, state => state.DefaultId != null && state.Volume != null ? (CapabilityState.SUPPORTED, "Default playback endpoint is readable.") : (CapabilityState.TEMPORARILY_UNAVAILABLE, "No active default playback endpoint; reconnect or select an audio device."));
    public Panel[] Displays(IDisplayProvider provider, int minimum) {
        Panel[] panels;
        try { panels = provider.Read(minimum); }
        catch (Exception ex) { Set("display.internal.brightness", Error(ex), "Display discovery unavailable."); Set("display.external.brightness", Error(ex), "Display discovery unavailable."); throw; }
        foreach (string kind in new[] { "internal", "external" }) {
            var matches = panels.Where(panel => panel.Kind == kind).ToArray();
            Set($"display.{kind}.brightness", matches.Any(panel => panel.Writable && panel.Brightness != null) ? CapabilityState.SUPPORTED : CapabilityState.UNSUPPORTED,
                matches.Any(panel => panel.Writable) ? "At least one connected display exposes supported brightness control." : $"No supported {kind} brightness endpoint was detected; monitor/driver/OSD support varies.");
        }
        return panels;
    }
    public T Feature<T>(string id, Func<T> read, Func<T, FeatureCapability> select) => Read(id, read, value => {
        var capability = select(value);
        return (Enum.TryParse<CapabilityState>(capability.Status, out var state) ? state : capability.Available ? CapabilityState.SUPPORTED : CapabilityState.UNKNOWN,
            capability.Reason ?? "Supported provider is available.");
    });
    public IReadOnlyList<HardwareCapability> Snapshot() {
        var now = DateTimeOffset.UtcNow;
        var result = Controls.Select(id => _observed.TryGetValue(id, out var value) ?
            now - value.CheckedAt > TimeSpan.FromMinutes(2) ? value with { Status = "TEMPORARILY_UNAVAILABLE", Reason = "Observation expired; request a fresh read-only detection or read this control." } : value :
            new HardwareCapability(id, "UNKNOWN", "Not yet observed. Detect capabilities from Windows setup or open the relevant control.", now)).ToList();
        var snapshot = sensors.Latest;
        foreach (var item in snapshot.Capabilities) {
            bool gpu = item.Key.StartsWith("gpu", StringComparison.OrdinalIgnoreCase);
            var status = item.Value.Status == "available" ? "SUPPORTED" : item.Value.CapabilityStatus;
            string reason = item.Value.Reason ?? "Sensor capability depends on the device and driver.";
            if (demand.Mode is HardwareDemand.ResourceMode.STANDBY or HardwareDemand.ResourceMode.PAUSED) { status = "DISABLED_BY_CONFIGURATION"; reason = "Expensive sensor sampling is suspended; ordinary authenticated controls remain available."; }
            else if (gpu && !demand.GpuEnabled(demand.Mode)) { status = "DISABLED_BY_CONFIGURATION"; reason = "GPU polling is disabled by policy to avoid waking discrete GPUs. Presence/sleep remains unknown."; }
            result.Add(new("sensor." + item.Key, status, reason, snapshot.SampledAt));
        }
        return result;
    }
    public bool RequestProbe(IServiceProvider services) {
        long now = Environment.TickCount64;
        if (Interlocked.Read(ref _lastProbe) != 0 && now - Interlocked.Read(ref _lastProbe) < 15000 || Interlocked.CompareExchange(ref _probing, 1, 0) != 0) return false;
        Interlocked.Exchange(ref _lastProbe, now);
        _ = Task.Run(() => {
            try {
                try { Audio(services.GetRequiredService<IAudioProvider>()); } catch { }
                try { Displays(services.GetRequiredService<IDisplayProvider>(), configuration.GetValue("DEVDECK_MIN_BRIGHTNESS", 15)); } catch { }
                try { Feature("audio.sessions", services.GetRequiredService<IAudioSessionProvider>().Read, value => value.Capability); } catch { }
                try { Feature("audio.microphone", services.GetRequiredService<IMicrophoneProvider>().Read, value => value.Capability); } catch { }
                try { Feature("media.transport", services.GetRequiredService<IMediaProvider>().Capability, value => value); } catch { }
                try { Feature("performance.asus.profile", services.GetRequiredService<IPerformanceProvider>().Read, value => value.Capability); } catch { }
            } finally { Volatile.Write(ref _probing, 0); }
        });
        return true;
    }
}
