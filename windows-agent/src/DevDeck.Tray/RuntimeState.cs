using System.Diagnostics;
using System.Globalization;
using System.Text.Json;

internal sealed record OwnedProcess(int Pid, int Session, string Started, string Path);

internal static class RuntimeState
{
    private static readonly JsonSerializerOptions Json = new() { PropertyNameCaseInsensitive = true };

    internal static bool IsAlive(OwnedProcess record)
    {
        try
        {
            using var process = Process.GetProcessById(record.Pid);
            return !process.HasExited && process.SessionId == record.Session &&
                process.StartTime.ToUniversalTime().Ticks.ToString(CultureInfo.InvariantCulture) == record.Started &&
                string.Equals(process.MainModule?.FileName, record.Path, StringComparison.OrdinalIgnoreCase);
        }
        catch (Exception) { return false; }
    }

    internal static string Read(string dataRoot)
    {
        try
        {
            using var json = JsonDocument.Parse(File.ReadAllText(System.IO.Path.Combine(dataRoot, "runtime.json")));
            return Evaluate(json.RootElement, DateTimeOffset.UtcNow, IsAlive);
        }
        catch (FileNotFoundException) { return "Stopped"; }
        catch (DirectoryNotFoundException) { return "Stopped"; }
        catch (Exception) { return "Status unavailable"; }
    }

    internal static string Evaluate(JsonElement data, DateTimeOffset now, Func<OwnedProcess, bool> isAlive)
    {
        bool Live(string name) => data.TryGetProperty(name, out var item) && item.ValueKind == JsonValueKind.Object &&
            item.Deserialize<OwnedProcess>(Json) is { } record && isAlive(record);
        if (!data.TryGetProperty("updatedAt", out var stamp) || !stamp.TryGetDateTimeOffset(out var updated) ||
            now - updated > TimeSpan.FromSeconds(30) || updated > now.AddSeconds(5) || !Live("manager"))
            return "Status unavailable";
        var state = data.GetProperty("state").GetString();
        if (state == "starting") return "Starting";
        if (state == "stopping") return "Stopping";
        if (!Live("backend") || !Live("agent")) return "Degraded";
        if (state != "running") return state == "reconnecting" ? "Reconnecting" : "Degraded";
        var transport = data.TryGetProperty("authenticatedTransport", out var route) ? route.GetString() : null;
        var mode = data.TryGetProperty("resourceMode", out var resource) ? resource.GetString() : null;
        return transport switch {
            "USB" => "Connected through USB", "WIFI" => "Connected through Wi-Fi",
            _ => mode == "STANDBY" ? "Standby" : "Running"
        };
    }
}
