using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;
using System.Collections.Concurrent;

[System.Runtime.Versioning.SupportedOSPlatform("windows")]
public sealed class WindowsDdcDisplays : IExternalDisplayProvider
{
    private const uint QueryOnlyActivePaths = 0x00000002;
    private const uint GetSourceName = 1;
    private const byte BrightnessVcpCode = 0x10;
    private const uint ErrorInsufficientBuffer = 122;
    private const uint ErrorSuccess = 0;
    private readonly ConcurrentDictionary<string, (bool Writable, DateTimeOffset CheckedAt)> writableCapabilities = new(StringComparer.Ordinal);

    public Panel[] Read(int minimum) => Enumerate(minimum).ToArray();

    public Panel[] Set(string id, int value, int minimum)
    {
        var selected = Enumerate(minimum).SingleOrDefault(p => p.Id == id) ?? throw new KeyNotFoundException();
        if (!selected.Writable || value < minimum || value > 100)
            throw new InvalidOperationException("The external display does not expose writable DDC/CI brightness.");

        var state = ReadMonitor(selected.Id);
        if (state is null || state.Value.Maximum <= 0) throw new InvalidOperationException("DDC/CI brightness is unavailable.");
        uint target = (uint)Math.Clamp(Math.Round(value * state.Value.Maximum / 100d), 0, state.Value.Maximum);
        try
        {
            if (!SetVcpFeature(state.Value.Handle, BrightnessVcpCode, target))
                throw new InvalidOperationException("The monitor rejected the DDC/CI brightness command.");
        }
        finally { DestroyPhysicalMonitor(state.Value.Handle); }

        var confirmed = ReadMonitor(selected.Id);
        if (confirmed is null || confirmed.Value.Maximum <= 0) throw new InvalidOperationException("External display brightness could not be confirmed.");
        try
        {
            if (Math.Abs(confirmed.Value.Current * 100d / confirmed.Value.Maximum - value) > 1.0)
                throw new InvalidOperationException("External display brightness could not be confirmed.");
        }
        finally { DestroyPhysicalMonitor(confirmed.Value.Handle); }
        return Read(minimum);
    }

    private Panel[] Enumerate(int minimum)
    {
        var externalSources = ActiveExternalSources();
        var monitors = new List<(IntPtr Handle, string Device)>();
        MonitorEnum callback = (handle, _, _, _) =>
        {
            var info = new MonitorInfo { Size = (uint)Marshal.SizeOf<MonitorInfo>(), Device = string.Empty };
            if (GetMonitorInfo(handle, ref info) && externalSources.Contains(info.Device))
                monitors.Add((handle, info.Device));
            return true;
        };
        if (!EnumDisplayMonitors(IntPtr.Zero, IntPtr.Zero, callback, IntPtr.Zero)) return [];

        var results = new List<Panel>();
        foreach (var (handle, device) in monitors)
        {
            if (!GetNumberOfPhysicalMonitorsFromHMONITOR(handle, out var count) || count == 0 || count > 32)
                continue;
            var physical = new PhysicalMonitor[count];
            if (!GetPhysicalMonitorsFromHMONITOR(handle, count, physical)) continue;
            var released = new bool[physical.Length];
            try
            {
                for (var index = 0; index < physical.Length; index++)
                {
                    var monitor = physical[index];
                    try
                    {
                        var id = CreateId(device, monitor.Description, index);
                        var name = string.IsNullOrWhiteSpace(monitor.Description) ? device : monitor.Description;
                        if (GetVcpFeatureAndVcpFeatureReply(monitor.Handle, BrightnessVcpCode,
                                out var valueType, out var current, out var maximum) && valueType == 1 && maximum > 0)
                        {
                            var percent = (int)Math.Clamp(Math.Round(current * 100d / maximum), 0, 100);
                            var writable = IsWritable(id, monitor.Handle);
                            results.Add(new Panel(id, percent, writable, minimum, "external", name,
                                writable ? null : "The monitor did not advertise writable DDC/CI brightness VCP 10."));
                        }
                        else
                        {
                            results.Add(new Panel(id, null, false, minimum, "external", name,
                                "The monitor does not report a continuous DDC/CI brightness value."));
                        }
                    }
                    finally { DestroyPhysicalMonitor(monitor.Handle); released[index] = true; }
                }
            }
            finally
            {
                for (var index = 0; index < physical.Length; index++)
                    if (!released[index]) DestroyPhysicalMonitor(physical[index].Handle);
            }
        }
        foreach (var entry in writableCapabilities.Where(entry => DateTimeOffset.UtcNow - entry.Value.CheckedAt > TimeSpan.FromMinutes(1)).ToArray())
            writableCapabilities.TryRemove(entry.Key, out _);
        return results.ToArray();
    }

    private bool IsWritable(string id, IntPtr monitor)
    {
        var now = DateTimeOffset.UtcNow;
        if (writableCapabilities.TryGetValue(id, out var cached) && now - cached.CheckedAt < TimeSpan.FromSeconds(30))
            return cached.Writable;
        var supported = SupportsBrightnessVcp(monitor);
        writableCapabilities[id] = (supported, now);
        return supported;
    }

    private static bool SupportsBrightnessVcp(IntPtr monitor)
    {
        if (!GetCapabilitiesStringLength(monitor, out var length) || length is 0 or > 65536) return false;
        var buffer = Marshal.AllocHGlobal(checked((int)length));
        try
        {
            if (!CapabilitiesRequestAndCapabilitiesReply(monitor, buffer, length)) return false;
            var capabilities = Marshal.PtrToStringAnsi(buffer, checked((int)length)) ?? string.Empty;
            var match = Regex.Match(capabilities, @"vcp\(([^)]*)\)", RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);
            return match.Success && Regex.IsMatch(match.Groups[1].Value, @"(?:^|[^0-9a-f])10(?:$|[^0-9a-f])", RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);
        }
        finally { Marshal.FreeHGlobal(buffer); }
    }

    private static (IntPtr Handle, uint Current, uint Maximum)? ReadMonitor(string id)
    {
        var handles = EnumeratePhysicalHandles();
        IntPtr found = IntPtr.Zero;
        uint foundCurrent = 0, foundMaximum = 0;
        try
        {
            foreach (var (monitorId, handle) in handles)
            {
                if (monitorId == id && GetVcpFeatureAndVcpFeatureReply(handle, BrightnessVcpCode, out var valueType, out var current, out var maximum) &&
                    valueType == 1 && maximum > 0)
                { found = handle; foundCurrent = current; foundMaximum = maximum; break; }
            }
        }
        finally
        {
            foreach (var (_, handle) in handles)
                if (handle != found) DestroyPhysicalMonitor(handle);
        }
        return found == IntPtr.Zero ? null : (found, foundCurrent, foundMaximum);
    }

    private static List<(string Id, IntPtr Handle)> EnumeratePhysicalHandles()
    {
        var externalSources = ActiveExternalSources();
        var monitors = new List<(IntPtr Handle, string Device)>();
        MonitorEnum callback = (handle, _, _, _) =>
        {
            var info = new MonitorInfo { Size = (uint)Marshal.SizeOf<MonitorInfo>(), Device = string.Empty };
            if (GetMonitorInfo(handle, ref info) && externalSources.Contains(info.Device)) monitors.Add((handle, info.Device));
            return true;
        };
        if (!EnumDisplayMonitors(IntPtr.Zero, IntPtr.Zero, callback, IntPtr.Zero)) return [];
        var results = new List<(string Id, IntPtr Handle)>();
        foreach (var (handle, device) in monitors)
        {
            if (!GetNumberOfPhysicalMonitorsFromHMONITOR(handle, out var count) || count == 0 || count > 32) continue;
            var physical = new PhysicalMonitor[count];
            if (!GetPhysicalMonitorsFromHMONITOR(handle, count, physical)) continue;
            for (var index = 0; index < physical.Length; index++)
            {
                var monitor = physical[index];
                results.Add((CreateId(device, monitor.Description, index), monitor.Handle));
            }
        }
        return results;
    }

    private static HashSet<string> ActiveExternalSources()
    {
        var result = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        if (GetDisplayConfigBufferSizes(QueryOnlyActivePaths, out var pathCount, out var modeCount) != ErrorSuccess || pathCount == 0)
            return result;
        var paths = new DisplayPath[pathCount];
        var modes = new DisplayMode[Math.Max(1, modeCount)];
        var status = QueryDisplayConfig(QueryOnlyActivePaths, ref pathCount, paths, ref modeCount, modes, IntPtr.Zero);
        if (status == ErrorInsufficientBuffer)
        {
            if (GetDisplayConfigBufferSizes(QueryOnlyActivePaths, out pathCount, out modeCount) != ErrorSuccess) return result;
            paths = new DisplayPath[pathCount];
            modes = new DisplayMode[Math.Max(1, modeCount)];
            status = QueryDisplayConfig(QueryOnlyActivePaths, ref pathCount, paths, ref modeCount, modes, IntPtr.Zero);
        }
        if (status != ErrorSuccess) return result;

        for (var index = 0; index < pathCount; index++)
        {
            var technology = paths[index].Target.OutputTechnology;
            // External analog, DVI/HDMI, DisplayPort/UDI, SDTV and wired indirect outputs.
            // Embedded, internal, wireless and virtual outputs are deliberately excluded.
            if (technology is not (>= 0u and <= 5u or 8u or 9u or 10u or 12u or 14u or 16u)) continue;
            var source = new SourceName
            {
                DeviceName = string.Empty,
                Header = new DeviceInfoHeader
                {
                    Type = GetSourceName,
                    Size = (uint)Marshal.SizeOf<SourceName>(),
                    AdapterId = paths[index].Source.AdapterId,
                    Id = paths[index].Source.Id
                }
            };
            if (DisplayConfigGetDeviceInfo(ref source) == ErrorSuccess && !string.IsNullOrWhiteSpace(source.DeviceName))
                result.Add(source.DeviceName);
        }
        return result;
    }

    private static string CreateId(string device, string description, int index) =>
        Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes($"{device}|{description}|{index}")))[..24];

    private delegate bool MonitorEnum(IntPtr monitor, IntPtr hdc, IntPtr rect, IntPtr data);
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct MonitorInfo { public uint Size; public Rect Monitor; public Rect Work; public uint Flags; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string Device; }
    [StructLayout(LayoutKind.Sequential)] private struct Rect { public int Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential)] private struct PhysicalMonitor { public IntPtr Handle; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Description; }
    [StructLayout(LayoutKind.Sequential)] private struct Luid { public uint LowPart; public int HighPart; }
    [StructLayout(LayoutKind.Sequential)] private struct DeviceInfoHeader { public uint Type, Size; public Luid AdapterId; public uint Id; }
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)] private struct SourceName { public DeviceInfoHeader Header; [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string DeviceName; }
    [StructLayout(LayoutKind.Sequential)] private struct PathSource { public Luid AdapterId; public uint Id, ModeIndex, StatusFlags; }
    [StructLayout(LayoutKind.Sequential)] private struct Rational { public uint Numerator, Denominator; }
    [StructLayout(LayoutKind.Sequential)] private struct PathTarget
    {
        public Luid AdapterId; public uint Id, ModeIndex, OutputTechnology, Rotation, Scaling;
        public Rational RefreshRate; public uint ScanLineOrdering; [MarshalAs(UnmanagedType.Bool)] public bool TargetAvailable; public uint StatusFlags;
    }
    [StructLayout(LayoutKind.Sequential)] private struct DisplayPath { public PathSource Source; public PathTarget Target; public uint Flags; }
    [StructLayout(LayoutKind.Explicit, Size = 64)] private struct DisplayMode { [FieldOffset(0)] private ulong Reserved; }

    [DllImport("user32.dll", SetLastError = true)] private static extern bool EnumDisplayMonitors(IntPtr dc, IntPtr clip, MonitorEnum callback, IntPtr data);
    [DllImport("user32.dll", EntryPoint = "GetMonitorInfoW", CharSet = CharSet.Unicode, SetLastError = true)] private static extern bool GetMonitorInfo(IntPtr monitor, ref MonitorInfo info);
    [DllImport("user32.dll")] private static extern int GetDisplayConfigBufferSizes(uint flags, out uint paths, out uint modes);
    [DllImport("user32.dll")] private static extern int QueryDisplayConfig(uint flags, ref uint pathCount, [Out] DisplayPath[] paths, ref uint modeCount, [Out] DisplayMode[] modes, IntPtr topologyId);
    [DllImport("user32.dll")] private static extern int DisplayConfigGetDeviceInfo(ref SourceName requestPacket);
    [DllImport("dxva2.dll", SetLastError = true)] private static extern bool GetNumberOfPhysicalMonitorsFromHMONITOR(IntPtr monitor, out uint count);
    [DllImport("dxva2.dll", SetLastError = true)] private static extern bool GetPhysicalMonitorsFromHMONITOR(IntPtr monitor, uint count, [Out] PhysicalMonitor[] physicalMonitors);
    [DllImport("dxva2.dll", SetLastError = true)] private static extern bool DestroyPhysicalMonitor(IntPtr monitor);
    [DllImport("dxva2.dll", SetLastError = true)] private static extern bool GetVcpFeatureAndVcpFeatureReply(IntPtr monitor, byte code, out uint type, out uint current, out uint maximum);
    [DllImport("dxva2.dll", SetLastError = true)] private static extern bool SetVcpFeature(IntPtr monitor, byte code, uint value);
    [DllImport("dxva2.dll", SetLastError = true)] private static extern bool GetCapabilitiesStringLength(IntPtr monitor, out uint length);
    [DllImport("dxva2.dll", SetLastError = true)] private static extern bool CapabilitiesRequestAndCapabilitiesReply(IntPtr monitor, IntPtr buffer, uint length);
}
