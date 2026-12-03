using System.Management;

public interface IHostHardwareIdentity { string? Manufacturer { get; } }
public sealed class WindowsHardwareIdentity : IHostHardwareIdentity {
    private readonly Lazy<string?> _manufacturer = new(Read);
    public string? Manufacturer => _manufacturer.Value;
    private static string? Read() {
        if (!OperatingSystem.IsWindows()) return null;
        try {
            using var query = new ManagementObjectSearcher("SELECT Manufacturer FROM Win32_ComputerSystem");
            using var rows = query.Get();
            foreach (ManagementObject row in rows) using (row) return row["Manufacturer"]?.ToString();
        } catch (Exception ex) when (ex is ManagementException or UnauthorizedAccessException or System.Runtime.InteropServices.COMException) { }
        return null;
    }
    public static bool IsAsus(string? manufacturer) => manufacturer != null &&
        (manufacturer.Trim().Equals("ASUS", StringComparison.OrdinalIgnoreCase) || manufacturer.Trim().StartsWith("ASUSTeK", StringComparison.OrdinalIgnoreCase));
}
