using System.Diagnostics;
using System.Diagnostics.CodeAnalysis;
using System.Text.Json;

[System.Runtime.Versioning.SupportedOSPlatform("windows")]
public sealed class GHelperPerformanceProvider(IHostHardwareIdentity identity) : IPerformanceProvider
{
    private static readonly string[] Profiles = ["silent", "balanced", "turbo"];
    private const int SilentKey = 0x7F;
    private const int BalancedKey = 0x80;
    private const int TurboKey = 0x81;

    public PerformanceState Read()
    {
        var probe = Inspect();
        return new PerformanceState(new FeatureCapability(probe.Available, probe.Reason, DateTimeOffset.UtcNow) { Status = probe.State },
            probe.Version, null, probe.Available ? Profiles : []);
    }

    public ProfileCommandResult SetProfile(string profile)
    {
        if (profile is not ("silent" or "balanced" or "turbo"))
            throw new ArgumentException("Unsupported performance profile.");
        var probe = Inspect();
        if (!probe.Available)
            return new ProfileCommandResult(profile, "unavailable", false, null, probe.Version, probe.Reason!);

        var key = profile switch { "silent" => SilentKey, "balanced" => BalancedKey, _ => TurboKey };
        if (!WindowsInput.SendGHelperProfileKey((ushort)key))
            return new ProfileCommandResult(profile, "unavailable", false, null, probe.Version,
                "The profile hotkey was not accepted by Windows.");

        return new ProfileCommandResult(profile, "sent", false, null, probe.Version,
            "The documented G-Helper command was sent; the active profile could not be verified.");
    }

    private Probe Inspect()
    {
        if (string.IsNullOrWhiteSpace(identity.Manufacturer)) return Probe.Unavailable(null, "Host manufacturer could not be detected; vendor controls remain disabled.", "UNKNOWN");
        if (!WindowsHardwareIdentity.IsAsus(identity.Manufacturer)) return Probe.Unavailable(null, "ASUS profile commands are not supported on this manufacturer. General Windows controls remain available.", "UNSUPPORTED");
        var expectedVersion = Environment.GetEnvironmentVariable("DEVDECK_GHELPER_VERIFIED_VERSION");
        if (!TryVersion(expectedVersion, out var verified))
            return Probe.Unavailable(null, "Optional G-Helper integration is disabled until the owner verifies its installed version and documented hotkeys.", "DISABLED_BY_CONFIGURATION");

        Process? match = null;
        string? actualVersion = null;
        try
        {
            int sessionId = Process.GetCurrentProcess().SessionId;
            foreach (var process in Process.GetProcessesByName("GHelper"))
            {
                if (process.SessionId != sessionId) { process.Dispose(); continue; }
                var executable = process.MainModule?.FileName;
                if (string.IsNullOrWhiteSpace(executable)) { process.Dispose(); continue; }
                var fileVersion = FileVersionInfo.GetVersionInfo(executable).FileVersion;
                if (!TryVersion(fileVersion, out var current)) { process.Dispose(); continue; }
                match = process;
                actualVersion = Normalize(current);
                break;
            }
        }
        catch (Exception ex) when (ex is InvalidOperationException or System.ComponentModel.Win32Exception or UnauthorizedAccessException or NotSupportedException)
        {
            match?.Dispose();
            return Probe.Unavailable(null, "G-Helper process details cannot be read safely in this session.");
        }

        if (match is null)
            return Probe.Unavailable(null, "G-Helper is not running in the logged-in interactive session.");

        using (match)
        {
            if (!TryVersion(actualVersion, out var currentVersion) || Normalize(currentVersion) != Normalize(verified))
                return Probe.Unavailable(actualVersion, "The running G-Helper version differs from the explicitly verified version.");

            var configPath = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "GHelper", "config.json");
            if (!File.Exists(configPath))
                return Probe.Unavailable(actualVersion, "The G-Helper configuration file is unavailable, so hotkey settings cannot be confirmed.");

            try
            {
                var info = new FileInfo(configPath);
                if (info.LastWriteTimeUtc > match.StartTime.ToUniversalTime().AddSeconds(1))
                    return Probe.Unavailable(actualVersion, "G-Helper must be restarted after its hotkey configuration changes.");
                using var document = JsonDocument.Parse(File.ReadAllText(configPath));
                var root = document.RootElement;
                if (Flag(root, "skip_hotkeys", false))
                    return Probe.Unavailable(actualVersion, "G-Helper's skip_hotkeys setting disables profile shortcuts.");
                if (Number(root, "keybind_profile_2", SilentKey) != SilentKey ||
                    Number(root, "keybind_profile_0", BalancedKey) != BalancedKey ||
                    Number(root, "keybind_profile_1", TurboKey) != TurboKey)
                    return Probe.Unavailable(actualVersion, "G-Helper profile keybindings differ from the verified F16/F17/F18 commands.");
                if (!HasDefaultModifiers(root))
                    return Probe.Unavailable(actualVersion, "G-Helper's profile shortcut modifier configuration differs from Ctrl+Shift+Alt.");
                return new Probe(true, null, actualVersion);
            }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or JsonException or InvalidOperationException)
            {
                return Probe.Unavailable(actualVersion, "G-Helper hotkey settings could not be verified.");
            }
        }
    }

    private static bool HasDefaultModifiers(JsonElement root)
    {
        if (!root.TryGetProperty("modifier_keybind_alt", out var value)) return true;
        if (value.ValueKind != JsonValueKind.String) return false;
        var modifiers = value.GetString()!.Split('-', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
        return modifiers.Length == 3 && modifiers.ToHashSet(StringComparer.OrdinalIgnoreCase)
            .SetEquals(["control", "shift", "alt"]);
    }

    private static bool Flag(JsonElement root, string name, bool fallback)
    {
        if (!root.TryGetProperty(name, out var value)) return fallback;
        return value.ValueKind switch
        {
            JsonValueKind.True => true,
            JsonValueKind.False => false,
            JsonValueKind.Number => value.TryGetInt32(out var number) && number != 0,
            _ => true
        };
    }

    private static int Number(JsonElement root, string name, int fallback) =>
        root.TryGetProperty(name, out var value) && value.TryGetInt32(out int number) ? number : fallback;

    private static bool TryVersion(string? text, [NotNullWhen(true)] out Version? version)
    {
        version = null;
        if (string.IsNullOrWhiteSpace(text)) return false;
        var clean = text.Split('+', 2)[0].Trim();
        return Version.TryParse(clean, out version);
    }

    private static string Normalize(Version version) =>
        $"{version.Major}.{version.Minor}.{Math.Max(0, version.Build)}.{Math.Max(0, version.Revision)}";

    private sealed record Probe(bool Available, string? Reason, string? Version, string State = "SUPPORTED")
    {
        internal static Probe Unavailable(string? version, string reason, string state = "TEMPORARILY_UNAVAILABLE") => new(false, reason, version, state);
    }
}
