using System.Runtime.InteropServices;

public sealed class HardwareDemand
{
    public enum ResourceMode { ACTIVE, ECO, STANDBY, PAUSED }
    public enum GpuMode { AUTO, ALWAYS_ENABLED, DISABLED }
    private readonly TimeProvider _time;
    private readonly object _gate = new();
    private ResourceMode _mode = ResourceMode.STANDBY;
    private DateTimeOffset _expires;
    public GpuMode Policy { get; }

    public HardwareDemand() : this(TimeProvider.System,
        Enum.TryParse<GpuMode>(Environment.GetEnvironmentVariable("DEVDECK_GPU_POLICY"), true, out var configured)
            ? configured
            : Environment.GetEnvironmentVariable("DEVDECK_POLL_GPU_SENSORS") == "true" ? GpuMode.ALWAYS_ENABLED : GpuMode.AUTO) { }

    public HardwareDemand(TimeProvider time, GpuMode policy) { _time = time; Policy = policy; }

    public void Renew(ResourceMode mode)
    {
        lock (_gate) { _mode = mode; _expires = _time.GetUtcNow().AddSeconds(16); }
    }

    public ResourceMode Mode
    {
        get { lock (_gate) return _time.GetUtcNow() < _expires ? _mode : ResourceMode.STANDBY; }
    }

    public bool GpuEnabled(ResourceMode mode) =>
        Policy == GpuMode.ALWAYS_ENABLED && mode is ResourceMode.ACTIVE or ResourceMode.ECO;

    [StructLayout(LayoutKind.Sequential)]
    private struct PowerState
    {
        public byte ACLineStatus, BatteryFlag, BatteryLifePercent, SystemStatusFlag;
        public uint BatteryLifeTime, BatteryFullLifeTime;
    }

    [DllImport("kernel32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GetSystemPowerStatus(out PowerState power);

    public static string Power() =>
        OperatingSystem.IsWindows() && GetSystemPowerStatus(out var state)
            ? state.ACLineStatus switch { 0 => "BATTERY", 1 => "AC", _ => "UNKNOWN" } : "UNKNOWN";

    public sealed record Request(string Mode);
}
