using System.Diagnostics;
using System.Net;
using System.Text.Json;

public sealed record AdbDeviceEntry(string Serial, string State);
public sealed record AdbTunnelStatus(string state, bool available, bool deviceSelected, int devicePort, int hostPort,
    DateTimeOffset checkedAt, string? reason);

public static partial class AdbDevicesParser
{
    public static IReadOnlyList<AdbDeviceEntry> Parse(string output)
    {
        var result = new List<AdbDeviceEntry>();
        foreach (var line in output.Split('\n', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries))
        {
            if (line.StartsWith("List of devices", StringComparison.OrdinalIgnoreCase) || line.StartsWith('*')) continue;
            var columns = line.Split(' ', StringSplitOptions.RemoveEmptyEntries);
            if (columns.Length >= 2) result.Add(new AdbDeviceEntry(columns[0], columns[1]));
        }
        return result;
    }

    public static bool IsUsbCandidate(string serial)
    {
        if (string.IsNullOrWhiteSpace(serial) || serial.StartsWith("emulator-", StringComparison.OrdinalIgnoreCase)) return false;
        if (serial.Contains(':')) return false;
        return !IPAddress.TryParse(serial, out _);
    }
}

public sealed class AdbTunnelManager : BackgroundService
{
    private readonly IConfiguration _configuration;
    private readonly ILogger<AdbTunnelManager> _logger;
    private readonly string _selectionPath;
    private volatile AdbTunnelStatus _status = new("NotConfigured", false, false, 8444, 8444, DateTimeOffset.UtcNow,
        "Select an authorized USB Android device with scripts/connect-usb.ps1.");

    public AdbTunnelManager(IConfiguration configuration, ILogger<AdbTunnelManager> logger)
    {
        _configuration = configuration;
        _logger = logger;
        var local = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        _selectionPath = configuration["DEVDECK_ADB_SELECTION_FILE"] ?? Path.Combine(local, "DEVDECK", "adb-device.json");
    }

    public AdbTunnelStatus Status() => _status;

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        while (!stoppingToken.IsCancellationRequested)
        {
            try { await CheckAndRestoreAsync(stoppingToken); }
            catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested) { break; }
            catch (Exception ex)
            {
                _logger.LogWarning("ADB tunnel check failed: {Reason}", ex.GetType().Name);
                _status = new("Error", false, false, _status.devicePort, _status.hostPort,
                    DateTimeOffset.UtcNow, "ADB tunnel check failed. Review the Windows Agent log.");
            }
            int seconds = _status.state == "NotConfigured" ? 10 : _status.available ? 4 : 3;
            await Task.Delay(TimeSpan.FromSeconds(seconds), stoppingToken);
        }
    }

    public override async Task StopAsync(CancellationToken cancellationToken)
    {
        await base.StopAsync(cancellationToken);
        try
        {
            if (!File.Exists(_selectionPath) || FindAdb() is not string adb) return;
            await using var file = File.OpenRead(_selectionPath);
            var selection = await JsonSerializer.DeserializeAsync<AdbSelection>(file,
                new JsonSerializerOptions(JsonSerializerDefaults.Web), cancellationToken);
            if (selection is not { MappingOwned: true } || !AdbDevicesParser.IsUsbCandidate(selection.Serial)
                || selection.DevicePort is < 1 or > 65535 || selection.HostPort is < 1 or > 65535) return;
            var maps = await RunAsync(adb, ["-s", selection.Serial, "reverse", "--list"], cancellationToken);
            if (maps.ExitCode == 0 && HasOwnedMapping(maps.Stdout, selection))
            {
                var removed = await RunAsync(adb, ["-s", selection.Serial, "reverse", "--remove",
                    $"tcp:{selection.DevicePort}"], cancellationToken);
                _logger.LogInformation("USB shutdown cleanup: {Result}", removed.ExitCode == 0 ? "removed" : "unavailable");
            }
        }
        catch (Exception ex) { _logger.LogWarning("USB shutdown cleanup unavailable: {ExceptionType}", ex.GetType().Name); }
    }

    private static bool HasOwnedMapping(string output, AdbSelection selection) =>
        output.Split('\n', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .Select(line => line.Split(' ', StringSplitOptions.RemoveEmptyEntries))
            .Any(parts => parts.Length is 2 or 3 && parts[^2] == $"tcp:{selection.DevicePort}" &&
                parts[^1] == $"tcp:{selection.HostPort}");

    private async Task CheckAndRestoreAsync(CancellationToken cancellationToken)
    {
        if (!File.Exists(_selectionPath))
        {
            _status = new("NotConfigured", false, false, _status.devicePort, _status.hostPort,
                DateTimeOffset.UtcNow, "Select a USB phone with scripts/connect-usb.ps1.");
            return;
        }

        await using var selectionFile = File.OpenRead(_selectionPath);
        var selection = await JsonSerializer.DeserializeAsync<AdbSelection>(selectionFile,
            new JsonSerializerOptions(JsonSerializerDefaults.Web), cancellationToken);
        if (selection is null || !AdbDevicesParser.IsUsbCandidate(selection.Serial)
            || (_configuration.GetValue<int?>("DEVDECK_ADB_USB_PORT") is int expectedPort &&
                (selection.DevicePort != expectedPort || selection.HostPort != expectedPort))
            || selection.DevicePort is < 1 or > 65535 || selection.HostPort is < 1 or > 65535 || !selection.MappingOwned)
        {
            _status = new("InvalidSelection", false, false, _status.devicePort, _status.hostPort,
                DateTimeOffset.UtcNow, "USB selection is invalid. Re-run scripts/connect-usb.ps1.");
            return;
        }

        var adb = FindAdb();
        if (adb is null)
        {
            _status = new("AdbUnavailable", false, true, selection.DevicePort, selection.HostPort,
                DateTimeOffset.UtcNow, "Android platform-tools adb.exe was not found.");
            return;
        }

        if (_status.available)
        {
            var current = await RunAsync(adb, ["-s", selection.Serial, "reverse", "--list"], cancellationToken);
            if (current.ExitCode == 0 && HasOwnedMapping(current.Stdout, selection))
            {
                _status = new("Connected", true, true, selection.DevicePort, selection.HostPort, DateTimeOffset.UtcNow, null);
                return;
            }
        }
        var listed = await RunAsync(adb, ["devices", "-l"], cancellationToken);
        if (listed.ExitCode != 0)
        {
            _status = new("AdbUnavailable", false, true, selection.DevicePort, selection.HostPort,
                DateTimeOffset.UtcNow, "ADB server is unavailable.");
            return;
        }
        var device = AdbDevicesParser.Parse(listed.Stdout).FirstOrDefault(item => item.Serial == selection.Serial);
        if (device is null || device.State != "device")
        {
            var state = device?.State switch { "unauthorized" => "Unauthorized", "offline" => "Offline", _ => "Disconnected" };
            _status = new(state, false, true, selection.DevicePort, selection.HostPort, DateTimeOffset.UtcNow,
                state == "Unauthorized" ? "Authorize USB debugging on the selected phone." : "The selected USB phone is not connected.");
            return;
        }

        var maps = await RunAsync(adb, ["-s", selection.Serial, "reverse", "--list"], cancellationToken);
        if (maps.ExitCode != 0)
        {
            _status = new("AdbUnavailable", false, true, selection.DevicePort, selection.HostPort,
                DateTimeOffset.UtcNow, "Unable to inspect the selected device's reverse mappings.");
            return;
        }
        var existing = maps.Stdout.Split('\n', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .Select(line => line.Split(' ', StringSplitOptions.RemoveEmptyEntries))
            .Select(parts => parts.Length == 3 ? parts[1..] : parts)
            .FirstOrDefault(parts => parts.Length >= 2 && parts[0] == $"tcp:{selection.DevicePort}");
        var expectedMapping = existing is { Length: >= 2 } && existing[1] == $"tcp:{selection.HostPort}";
        if (!expectedMapping && existing is not null)
        {
            _status = new("PortConflict", false, true, selection.DevicePort, selection.HostPort,
                DateTimeOffset.UtcNow, "The dedicated DEVDECK port is mapped to a different host target.");
            return;
        }
        if (!expectedMapping)
        {
            var mapped = await RunAsync(adb, ["-s", selection.Serial, "reverse", "--no-rebind",
                $"tcp:{selection.DevicePort}", $"tcp:{selection.HostPort}"], cancellationToken);
            if (mapped.ExitCode != 0)
            {
                _status = new("MappingFailed", false, true, selection.DevicePort, selection.HostPort,
                    DateTimeOffset.UtcNow, "ADB could not restore the DEVDECK reverse port mapping.");
                return;
            }
        }
        _status = new("Connected", true, true, selection.DevicePort, selection.HostPort, DateTimeOffset.UtcNow, null);
    }

    private string? FindAdb()
    {
        var configured = _configuration["DEVDECK_ADB_PATH"];
        if (!string.IsNullOrWhiteSpace(configured) && File.Exists(configured)) return configured;
        var sdk = Environment.GetEnvironmentVariable("ANDROID_HOME") ?? Environment.GetEnvironmentVariable("ANDROID_SDK_ROOT");
        var fromSdk = sdk is null ? null : Path.Combine(sdk, "platform-tools", "adb.exe");
        if (fromSdk is not null && File.Exists(fromSdk)) return fromSdk;
        var standard = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Android", "Sdk", "platform-tools", "adb.exe");
        if (File.Exists(standard)) return standard;
        var path = Environment.GetEnvironmentVariable("PATH")?.Split(Path.PathSeparator)
            .Select(part => Path.Combine(part.Trim('"'), "adb.exe")).FirstOrDefault(File.Exists);
        return path;
    }

    private static async Task<AdbResult> RunAsync(string executable, IReadOnlyList<string> args, CancellationToken cancellationToken)
    {
        var start = new ProcessStartInfo(executable)
        {
            UseShellExecute = false,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            CreateNoWindow = true,
        };
        start.Environment.Remove("ADB_SERVER_SOCKET");
        start.Environment.Remove("ANDROID_ADB_SERVER_ADDRESS");
        start.Environment.Remove("ANDROID_ADB_SERVER_PORT");
        if (System.Net.NetworkInformation.IPGlobalProperties.GetIPGlobalProperties().GetActiveTcpListeners()
            .Any(listener => listener.Port == 5037 && !IPAddress.IsLoopback(listener.Address)))
            return new(-1, "", "ADB server must only listen on loopback");
        foreach (var argument in args) start.ArgumentList.Add(argument);
        using var process = new Process { StartInfo = start };
        if (!process.Start()) return new(-1, "", "Unable to start adb.exe");
        var stdout = process.StandardOutput.ReadToEndAsync(cancellationToken);
        var stderr = process.StandardError.ReadToEndAsync(cancellationToken);
        using var timeout = CancellationTokenSource.CreateLinkedTokenSource(cancellationToken);
        timeout.CancelAfter(TimeSpan.FromSeconds(3));
        try { await process.WaitForExitAsync(timeout.Token); }
        catch (OperationCanceledException)
        {
            try { process.Kill(true); } catch (InvalidOperationException) { }
            if (cancellationToken.IsCancellationRequested) throw;
            return new(-1, "", "adb.exe timed out");
        }
        return new(process.ExitCode, await stdout, await stderr);
    }

    private sealed record AdbSelection(string Serial, int DevicePort, int HostPort, bool MappingOwned);
    private sealed record AdbResult(int ExitCode, string Stdout, string Stderr);
}
