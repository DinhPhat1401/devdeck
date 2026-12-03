using Microsoft.Win32;

public sealed record ApplicationCandidate(string Id, string Name, string Icon, string? Executable, string Status);
public sealed class WindowsApplicationDiscovery {
    private static readonly (string Id, string Name, string Icon, string Exe, string? Relative)[] Known = [
        ("browser-edge", "Microsoft Edge", "globe", "msedge.exe", null),
        ("browser-chrome", "Google Chrome", "globe", "chrome.exe", null),
        ("browser-firefox", "Mozilla Firefox", "globe", "firefox.exe", null),
        ("vscode", "Visual Studio Code", "code", "Code.exe", @"Programs\Microsoft VS Code\Code.exe"),
        ("idea", "IntelliJ IDEA", "code", "idea64.exe", null),
        ("terminal", "Windows Terminal", "terminal", "wt.exe", @"Microsoft\WindowsApps\wt.exe"),
        ("postman", "Postman", "app", "Postman.exe", @"Postman\Postman.exe"),
        ("spotify", "Spotify", "music", "Spotify.exe", null),
        ("teams", "Microsoft Teams", "app", "ms-teams.exe", null)
    ];
    public IReadOnlyList<ApplicationCandidate> Discover() => Known.Select(item => {
        string? path = Find(item.Exe);
        if (path == null && item.Relative != null) {
            var candidate = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), item.Relative);
            if (IsLocalExecutable(candidate)) path = Path.GetFullPath(candidate);
        }
        return new ApplicationCandidate(item.Id, item.Name, item.Icon, path, path == null ? "MISSING" : "DETECTED_NOT_APPROVED");
    }).ToArray();
    private static string? Find(string executable) {
        if (!OperatingSystem.IsWindows()) return null;
        foreach (var hive in new[] { RegistryHive.CurrentUser, RegistryHive.LocalMachine })
            foreach (var view in new[] { RegistryView.Registry64, RegistryView.Registry32 }) {
                try {
                    using var root = RegistryKey.OpenBaseKey(hive, view);
                    using var key = root.OpenSubKey(@"SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\" + executable);
                    if (key?.GetValue(null) is string raw) {
                        string path = raw.Trim().Trim('"');
                        if (IsLocalExecutable(path)) return Path.GetFullPath(path);
                    }
                } catch (Exception ex) when (ex is UnauthorizedAccessException or IOException or System.Security.SecurityException) { }
            }
        return null;
    }
    public static bool IsLocalExecutable(string path) => Path.IsPathFullyQualified(path) && !path.StartsWith(@"\\") && !path.StartsWith("//")
        && path.EndsWith(".exe", StringComparison.OrdinalIgnoreCase) && File.Exists(path);
}
