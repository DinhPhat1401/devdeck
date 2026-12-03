using System.Diagnostics;
using System.Net;
using System.Text.Json;

public sealed record AdbDeviceEntry(string Serial, string State, string Model = "Android device");
public sealed record AdbTunnelStatus(string state, bool available, bool deviceSelected, int devicePort, int hostPort,
    DateTimeOffset checkedAt, string? reason);
public sealed record AdbRegistration(string Serial, int DevicePort, int HostPort);
public sealed record AdbSelection(string Serial, int DevicePort, int HostPort, bool MappingOwned,
    bool Approved = true, bool Intent = false, int Version = 2);
public sealed record AdbResult(int ExitCode, string Stdout, string Stderr);

public static class AdbDevicesParser
{
    public static IReadOnlyList<AdbDeviceEntry> Parse(string output) => output.Split('\n', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
        .Where(line => !line.StartsWith("List of devices") && !line.StartsWith('*'))
        .Select(line => line.Split((char[]?)null, StringSplitOptions.RemoveEmptyEntries))
        .Where(parts => parts.Length >= 2)
        .Select(parts => new AdbDeviceEntry(parts[0], parts[1], parts.FirstOrDefault(p => p.StartsWith("model:"))?[6..] ?? "Android device")).ToList();
    // This is only a lexical prefilter. The runtime also verifies ADB's selected USB transport.
    public static bool IsUsbCandidate(string serial) => !string.IsNullOrWhiteSpace(serial) && serial.Length <= 128
        && serial.All(c => char.IsAsciiLetterOrDigit(c) || c is '-' or '_' or '.')
        && !serial.StartsWith("emulator-", StringComparison.OrdinalIgnoreCase) && !IPAddress.TryParse(serial, out _);
}

public interface IAdbCommands { Task<AdbResult> Run(IReadOnlyList<string> args, CancellationToken cancellationToken); }
public sealed class AdbTunnelManager : BackgroundService
{
    private readonly IConfiguration _configuration;
    private readonly ILogger<AdbTunnelManager> _logger;
    private readonly IAdbCommands _commands;
    private readonly string _selectionPath;
    private readonly SemaphoreSlim _gate = new(1, 1);
    private readonly FileStream _ownerLease;
    private volatile AdbTunnelStatus _status = new("NotConfigured", false, false, 8444, 8444, DateTimeOffset.UtcNow, "Register an authorized physical USB phone from the Windows tray.");
    public AdbTunnelManager(IConfiguration configuration, ILogger<AdbTunnelManager> logger, IAdbCommands commands)
    {
        _configuration = configuration; _logger = logger; _commands = commands;
        _selectionPath = configuration["DEVDECK_ADB_SELECTION_FILE"] ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "DEVDECK", "adb-device.json");
        Directory.CreateDirectory(Path.GetDirectoryName(Path.GetFullPath(_selectionPath))!);
        // Hold ownership for the complete runtime, including shutdown cleanup; the OS releases it after a crash.
        _ownerLease = File.Open(_selectionPath + ".owner.lock", FileMode.OpenOrCreate, FileAccess.ReadWrite, FileShare.None);
    }
    public override void Dispose() { base.Dispose(); _ownerLease.Dispose(); }
    public AdbTunnelStatus Status() => _status;
    private void Status(string state, AdbSelection? selection, string? reason = null) => _status = new(state, state == "TunnelReady", selection?.Approved == true,
        selection?.DevicePort ?? 8444, selection?.HostPort ?? 8444, DateTimeOffset.UtcNow, reason);
    private FileStream Lease() { Directory.CreateDirectory(Path.GetDirectoryName(Path.GetFullPath(_selectionPath))!); return File.Open(_selectionPath + ".lock", FileMode.OpenOrCreate, FileAccess.ReadWrite, FileShare.None); }
    private AdbSelection? Read() {
        if (!File.Exists(_selectionPath)) return null;
        if (new FileInfo(_selectionPath).Length > 4096) throw new InvalidDataException("USB selection oversized");
        var selection = JsonSerializer.Deserialize<AdbSelection>(File.ReadAllText(_selectionPath), new JsonSerializerOptions(JsonSerializerDefaults.Web));
        if (selection == null || !AdbDevicesParser.IsUsbCandidate(selection.Serial) || selection.DevicePort is < 1024 or > 65535 || selection.HostPort is < 1024 or > 65535
            || selection.Version != 2 || (_configuration.GetValue<int?>("DEVDECK_ADB_USB_PORT") is int port && (selection.DevicePort != port || selection.HostPort != port)))
            throw new InvalidDataException("Invalid USB registration");
        return selection;
    }
    private void Save(AdbSelection selection) {
        string temp = _selectionPath + "." + Guid.NewGuid().ToString("N") + ".tmp";
        try {
            using (var stream = new FileStream(temp, FileMode.CreateNew, FileAccess.Write, FileShare.None, 4096, FileOptions.WriteThrough)) {
                JsonSerializer.Serialize(stream, selection, new JsonSerializerOptions(JsonSerializerDefaults.Web)); stream.Flush(true);
            }
            File.Move(temp, _selectionPath, true);
        } finally { if (File.Exists(temp)) File.Delete(temp); }
    }
    public async Task<IReadOnlyList<AdbDeviceEntry>> Candidates(CancellationToken token) {
        var listed = await _commands.Run(["devices", "-l"], token);
        if (listed.ExitCode != 0) throw new InvalidOperationException("ADB unavailable");
        var candidates = new List<AdbDeviceEntry>();
        foreach (var item in AdbDevicesParser.Parse(listed.Stdout).Where(d => AdbDevicesParser.IsUsbCandidate(d.Serial)).Take(16)) {
            if (item.State != "device") { candidates.Add(item); continue; }
            if (await IsPhysical(item.Serial, token)) candidates.Add(item);
        }
        return candidates;
    }
    private async Task<bool> IsPhysical(string serial, CancellationToken token) =>
        (await _commands.Run(["-s", serial, "wait-for-usb-device"], token)).ExitCode == 0;
    public async Task Register(AdbRegistration registration, CancellationToken token) {
        if (!AdbDevicesParser.IsUsbCandidate(registration.Serial) || registration.DevicePort is < 1024 or > 65535 || registration.HostPort is < 1024 or > 65535)
            throw new ArgumentException("Invalid explicit USB registration");
        int expected = _configuration.GetValue("DEVDECK_ADB_USB_PORT", 8444);
        if (registration.DevicePort != expected || registration.HostPort != expected) throw new ArgumentException("Use the configured dedicated USB TLS port");
        await _gate.WaitAsync(token);
        try {
            using var lease = Lease(); var previous = Read();
            if (previous != null && previous.Serial != registration.Serial && (previous.Approved || previous.MappingOwned || previous.Intent)) throw new InvalidOperationException("Reconnect and clean up the previous owned mapping before replacing its registration");
            if (!await IsPhysical(registration.Serial, token)) throw new InvalidOperationException("Selected device is not an authorized physical USB transport");
            var selection = previous?.Serial == registration.Serial ? previous with { Approved = true } : new AdbSelection(registration.Serial, registration.DevicePort, registration.HostPort, false);
            Save(selection); await Restore(selection, token);
        } finally { _gate.Release(); }
    }
    public async Task Disconnect(CancellationToken token) {
        await _gate.WaitAsync(token);
        try {
            using var lease = Lease(); var selection = Read(); if (selection == null) return;
            // Disable restoration durably before attempting cleanup.
            selection = selection with { Approved = false }; Save(selection);
            await RemoveOwned(selection, token); Status("Disabled", selection);
        } finally { _gate.Release(); }
    }
    public async Task Check(CancellationToken token) {
        await _gate.WaitAsync(token);
        try {
            using var lease = Lease(); var selection = Read();
            if (selection == null || !selection.Approved) { Status(selection == null ? "NotConfigured" : "Disabled", selection); return; }
            await Restore(selection, token);
        } finally { _gate.Release(); }
    }
    private static string[]? Mapping(string output, int port) => output.Split('\n', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
        .Select(line => line.Split((char[]?)null, StringSplitOptions.RemoveEmptyEntries))
        .FirstOrDefault(parts => parts.Length is 2 or 3 && parts[^2] == $"tcp:{port}");
    private async Task Restore(AdbSelection selection, CancellationToken token) {
        // Healthy path performs one scoped mapping query; full USB validation is repeated on loss/registration.
        if (!_status.available && !await IsPhysical(selection.Serial, token)) {
            var listed = await _commands.Run(["devices", "-l"], token);
            var device = AdbDevicesParser.Parse(listed.Stdout).FirstOrDefault(d => d.Serial == selection.Serial);
            Status(device?.State switch { "unauthorized" => "Unauthorized", "offline" => "Offline", "device" => "NotPhysicalUsb", _ => "Disconnected" }, selection, "Check the registered phone and USB debugging authorization."); return;
        }
        var maps = await _commands.Run(["-s", selection.Serial, "reverse", "--list"], token);
        if (maps.ExitCode != 0) { Status("AdbUnavailable", selection); return; }
        var mapping = Mapping(maps.Stdout, selection.DevicePort);
        if (mapping != null) {
            if (!selection.MappingOwned || selection.Intent || mapping[^1] != $"tcp:{selection.HostPort}") {
                Status("OwnershipConflict", selection, "Existing mapping ownership is uncertain. No mapping was changed; resolve the dedicated port explicitly."); return;
            }
            Status("TunnelReady", selection, "Tunnel ready; backend TLS authentication is verified separately. Exact HTTP client attribution is unavailable."); return;
        }
        if (_status.available && !await IsPhysical(selection.Serial, token)) { Status("Disconnected", selection); return; }
        // Write intent first. After a crash, an existing mapping with this intent is never automatically claimed or removed.
        var intent = selection with { MappingOwned = false, Intent = true }; Save(intent);
        var mapped = await _commands.Run(["-s", selection.Serial, "reverse", "--no-rebind", $"tcp:{selection.DevicePort}", $"tcp:{selection.HostPort}"], token);
        if (mapped.ExitCode != 0) { Status("MappingUnconfirmed", selection, "Mapping result unknown. Inspect the dedicated port; automatic replay is suspended if a mapping exists."); return; }
        var confirmed = await _commands.Run(["-s", selection.Serial, "reverse", "--list"], token);
        if (confirmed.ExitCode != 0 || Mapping(confirmed.Stdout, selection.DevicePort)?[^1] != $"tcp:{selection.HostPort}") { Status("MappingUnconfirmed", selection); return; }
        var owned = selection with { MappingOwned = true, Intent = false };
        try { Save(owned); }
        catch {
            // Creation succeeded in this process and was verified. Remove only that exact fresh mapping.
            var current = await _commands.Run(["-s", selection.Serial, "reverse", "--list"], CancellationToken.None);
            if (current.ExitCode == 0 && Mapping(current.Stdout, selection.DevicePort)?[^1] == $"tcp:{selection.HostPort}")
                await _commands.Run(["-s", selection.Serial, "reverse", "--remove", $"tcp:{selection.DevicePort}"], CancellationToken.None);
            throw;
        }
        Status("TunnelReady", owned, "Backend identity and controller authorization must still be verified.");
        _logger.LogInformation("USB mapping restored and ownership persisted");
    }
    private async Task RemoveOwned(AdbSelection selection, CancellationToken token) {
        if (!selection.MappingOwned || selection.Intent || !await IsPhysical(selection.Serial, token)) return;
        var maps = await _commands.Run(["-s", selection.Serial, "reverse", "--list"], token);
        if (maps.ExitCode != 0 || Mapping(maps.Stdout, selection.DevicePort)?[^1] != $"tcp:{selection.HostPort}") return;
        if ((await _commands.Run(["-s", selection.Serial, "reverse", "--remove", $"tcp:{selection.DevicePort}"], token)).ExitCode == 0)
            Save(selection with { MappingOwned = false, Intent = false });
    }
    protected override async Task ExecuteAsync(CancellationToken token) {
        int failures = 0;
        while (!token.IsCancellationRequested) {
            try { await Check(token); failures = _status.available ? 0 : Math.Min(failures + 1, 4); }
            catch (OperationCanceledException) when (token.IsCancellationRequested) { break; }
            catch (Exception ex) { Status("Error", null, "USB configuration or ADB unavailable. Review owner diagnostics."); _logger.LogWarning("USB lifecycle error: {Type}", ex.GetType().Name); failures = Math.Min(failures + 1, 4); }
            await Task.Delay(TimeSpan.FromSeconds(_status.available ? 5 : Math.Min(30, 2 << failures)), token);
        }
    }
    public override async Task StopAsync(CancellationToken token) {
        await base.StopAsync(token); await _gate.WaitAsync(token);
        try { using var lease = Lease(); var selection = Read(); if (selection != null) await RemoveOwned(selection, token); }
        catch (Exception ex) { _logger.LogWarning("USB shutdown cleanup unavailable: {Type}", ex.GetType().Name); }
        finally { _gate.Release(); }
    }
}

public sealed class AdbCommands(IConfiguration configuration) : IAdbCommands
{
    private readonly IConfiguration _configuration = configuration;
    public async Task<AdbResult> Run(IReadOnlyList<string> args, CancellationToken token) {
        string? adb = FindAdb();
        return adb == null ? new(-1, "", "Platform Tools unavailable") : await RunAsync(adb, args, token);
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
        start.Environment["ADB_MDNS_AUTO_CONNECT"] = "";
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

}
