using System.Management;
using System.Security.Cryptography;
using System.Text;

[System.Runtime.Versioning.SupportedOSPlatform("windows")]
public sealed class WindowsDisplays(IExternalDisplayProvider external) : IDisplayProvider {
    private static string Id(string instance) => Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(instance)))[..24];
    private static void Query(string type, Action<ManagementObject> visit) {
        using var search = new ManagementObjectSearcher(@"root\wmi", $"SELECT * FROM {type} WHERE Active = TRUE");
        using var rows = search.Get();
        foreach (ManagementObject row in rows) using (row) visit(row);
    }
    private static void OptionalQuery(string type, Action<ManagementObject> visit) {
        try { Query(type, visit); }
        catch (ManagementException e) when (e.ErrorCode is ManagementStatus.InvalidClass or ManagementStatus.NotSupported) { }
    }
    public Panel[] Read(int minimum) {
        var panels = new Dictionary<string, Panel>();
        OptionalQuery("WmiMonitorConnectionParams", row => {
            uint tech = unchecked((uint)Convert.ToInt32(row["VideoOutputTechnology"]));
            if (tech is 6 or 11 or 13 or 0x80000000) {
                var id = Id((string)row["InstanceName"]);
                panels[id] = new Panel(id, null, false, minimum, "internal", (string?)row["InstanceName"], "Internal panel uses WMI brightness controls.");
            }
        });
        foreach (var display in external.Read(minimum)) panels[display.Id] = display;
        if (!panels.Values.Any(p => p.Kind == "internal")) return panels.Values.ToArray();
        var safeLevels = new HashSet<string>();
        OptionalQuery("WmiMonitorBrightness", row => {
            var id = Id((string)row["InstanceName"]);
            if (row["Level"] is byte[] levels && levels.Any(v => v >= minimum && v <= 100)) safeLevels.Add(id);
            if (panels.TryGetValue(id, out var p) && row["CurrentBrightness"] is byte level && level <= 100)
                panels[id] = p with { Brightness = level };
        });
        OptionalQuery("WmiMonitorBrightnessMethods", row => {
            var id = Id((string)row["InstanceName"]);
            if (panels.TryGetValue(id, out var p) && p.Brightness.HasValue && safeLevels.Contains(id))
                panels[id] = p with { Writable = true };
        });
        return panels.Values.ToArray();
    }
    public Panel[] Set(string id, int value, int minimum) {
        var panel = Read(minimum).SingleOrDefault(p => p.Id == id) ?? throw new KeyNotFoundException();
        if (panel.Kind == "external") return external.Set(id, value, minimum);
        if (!panel.Writable || value < minimum || value > 100) throw new InvalidOperationException();
        int? target = null;
        Query("WmiMonitorBrightness", row => {
            if (Id((string)row["InstanceName"]) == id && row["Level"] is byte[] levels)
                target = levels.Where(v => v >= value && v <= 100).Select(v => (int?)v).Min();
        });
        if (target is null) throw new InvalidOperationException("No supported safe brightness level.");
        bool applied = false;
        Query("WmiMonitorBrightnessMethods", row => {
            if (Id((string)row["InstanceName"]) != id) return;
            using var args = row.GetMethodParameters("WmiSetBrightness");
            args["Timeout"] = 0u;
            args["Brightness"] = (byte)target.Value;
            using var result = row.InvokeMethod("WmiSetBrightness", args, null);
            applied = Convert.ToUInt32(result["ReturnValue"]) == 0;
        });
        var actual = Read(minimum);
        if (!applied || !actual.Any(p => p.Id == id && p.Brightness == target)) throw new InvalidOperationException("Brightness not confirmed.");
        return actual;
    }
}
