using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text.Json;
using System.Text.Json.Nodes;

internal sealed record RuntimeCheck(string Id, bool Ready, string Explanation, string? OfficialUrl = null);
internal static class HostPrerequisites {
    internal static async Task<IReadOnlyList<RuntimeCheck>> Detect() {
        var result = new List<RuntimeCheck> {
            new("windows", OperatingSystem.IsWindows() && Environment.OSVersion.Version.Build >= 22000 && RuntimeInformation.OSArchitecture == Architecture.X64 && Environment.Is64BitProcess,
                "This candidate targets Windows 11 x64. Other systems are not certified by this build.", "https://learn.microsoft.com/dotnet/core/install/windows")
        };
        var java = await Run("java.exe", ["-version"]);
        bool java21 = System.Text.RegularExpressions.Regex.IsMatch(java, "(?:version\\s+\\\"|openjdk\\s+)21(?:[.\\\" ]|$)");
        result.Add(new("java", java21, java21 ? "Java 21 detected." : "Install a Java 21 x64 runtime from your chosen verified vendor.", "https://adoptium.net/temurin/releases/?version=21"));
        var runtimes = await Run("dotnet.exe", ["--list-runtimes"]);
        result.Add(new("dotnet", runtimes.Contains("Microsoft.AspNetCore.App 10.") && runtimes.Contains("Microsoft.WindowsDesktop.App 10."), "ASP.NET Core Runtime 10 and .NET Desktop Runtime 10 x64 are required; no SDK is needed for normal use.", "https://dotnet.microsoft.com/download/dotnet/10.0"));
        var shell = await Run("pwsh.exe", ["-NoProfile", "-NonInteractive", "-Command", "$PSVersionTable.PSVersion.ToString()"]);
        bool powerShell = Version.TryParse(shell.Trim(), out var version) && version >= new Version(7,4);
        result.Add(new("powershell", powerShell, powerShell ? "PowerShell 7.4+ detected; the existing supervisor runs hidden." : "Install PowerShell 7.4+ (pwsh.exe). Windows PowerShell 5.1 is not compatible.", "https://learn.microsoft.com/powershell/scripting/install/installing-powershell-on-windows"));
        return result;
    }
    private static async Task<string> Run(string file, string[] arguments) {
        try {
            var start = new ProcessStartInfo(file) { UseShellExecute=false, CreateNoWindow=true, RedirectStandardOutput=true, RedirectStandardError=true };
            foreach (var arg in arguments) start.ArgumentList.Add(arg);
            using var process = Process.Start(start); if (process == null) return "";
            var stdout=process.StandardOutput.ReadToEndAsync(); var stderr=process.StandardError.ReadToEndAsync();
            using var timeout=new CancellationTokenSource(TimeSpan.FromSeconds(5));
            try { await process.WaitForExitAsync(timeout.Token); } catch (OperationCanceledException) { process.Kill(); return ""; }
            return process.ExitCode == 0 ? await stdout + await stderr : "";
        } catch (System.ComponentModel.Win32Exception) { return ""; }
    }
}

internal static class HostConfiguration {
    internal static JsonObject Read(string dataRoot) {
        string path=Path.Combine(dataRoot,"production.json");
        if (new FileInfo(path).Length > 65536) throw new InvalidDataException("Configuration too large");
        var config=JsonNode.Parse(File.ReadAllText(path), documentOptions:new JsonDocumentOptions { MaxDepth=32 })?.AsObject() ?? throw new InvalidDataException();
        int version=config["version"]?.GetValue<int>() ?? 0;
        if (version is not (1 or 2)) throw new InvalidDataException("Unsupported configuration version; restore a compatible backup.");
        return config;
    }
    internal static void ConfigureAdb(string dataRoot,string executable) {
        if (!Path.IsPathFullyQualified(executable) || executable.StartsWith(@"\\") || !Path.GetFileName(executable).Equals("adb.exe",StringComparison.OrdinalIgnoreCase) || !File.Exists(executable))
            throw new InvalidDataException("Choose the official local adb.exe from Android SDK Platform Tools.");
        using var lease=File.Open(Path.Combine(dataRoot,"owner.lock"),FileMode.OpenOrCreate,FileAccess.ReadWrite,FileShare.None);
        var config=Read(dataRoot);
        string backupRoot=Path.Combine(dataRoot,"backups"); Directory.CreateDirectory(backupRoot);
        File.Copy(Path.Combine(dataRoot,"production.json"),Path.Combine(backupRoot,"production-before-adb-"+Guid.NewGuid().ToString("N")+".json"));
        config["adbPath"]=Path.GetFullPath(executable);
        Atomic(dataRoot,"production.json",config.ToJsonString(new JsonSerializerOptions { WriteIndented=true }));
    }
    internal static void Complete(string dataRoot) {
        Directory.CreateDirectory(dataRoot);
        Atomic(dataRoot,"onboarding.json",JsonSerializer.Serialize(new { version=1, completedAt=DateTimeOffset.UtcNow }));
    }
    private static void Atomic(string root,string name,string json) {
        string path=Path.Combine(root,name), temp=path+"."+Guid.NewGuid().ToString("N")+".tmp";
        try { File.WriteAllText(temp,json); File.Move(temp,path,true); } finally { if (File.Exists(temp)) File.Delete(temp); }
    }
}
