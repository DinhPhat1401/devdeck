using System.Net;
using System.Net.NetworkInformation;
using System.Runtime.InteropServices;

public sealed record LanInterface(string id, string name, string category, string[] addresses);
public sealed class WindowsNetworkPolicy : BackgroundService
{
    private volatile LanInterface[] _latest = [];
    public IReadOnlyList<LanInterface> Snapshot() => _latest;
    protected override async Task ExecuteAsync(CancellationToken token) {
        while (!token.IsCancellationRequested) {
            _latest = Read();
            await Task.Delay(TimeSpan.FromSeconds(3), token);
        }
    }
    private static LanInterface[] Read() {
        if (!OperatingSystem.IsWindows()) return [];
        object? manager = null;
        try {
            var categories = new Dictionary<Guid, int>();
            var type = Type.GetTypeFromCLSID(new Guid("DCB00C01-570F-4A9B-8D69-199FDBA5723B"), true)!;
            manager = Activator.CreateInstance(type)!;
            dynamic networks = ((dynamic)manager).GetNetworks(1);
            foreach (dynamic network in networks) {
                try {
                    int category = (int)network.GetCategory();
                    foreach (dynamic connection in network.GetNetworkConnections()) {
                        try {
                            Guid id = (Guid)connection.GetAdapterId();
                            // Any public category on the adapter makes it ineligible.
                            categories[id] = categories.TryGetValue(id, out int old) ? Math.Min(old, category) : category;
                        } finally { Marshal.ReleaseComObject(connection); }
                    }
                } finally { Marshal.ReleaseComObject(network); }
            }
            Marshal.ReleaseComObject(networks);
            return NetworkInterface.GetAllNetworkInterfaces().Where(nic => nic.OperationalStatus == OperationalStatus.Up && nic.NetworkInterfaceType != NetworkInterfaceType.Loopback)
                .Select(nic => {
                    int category = Guid.TryParse(nic.Id, out var id) && categories.TryGetValue(id, out int value) ? value : -1;
                    var addresses = nic.GetIPProperties().UnicastAddresses.Select(value => value.Address).Where(IsPrivate).Select(value => value.ToString()).ToArray();
                    return new LanInterface(nic.Id, nic.Name, category == 1 ? "PRIVATE" : category == 2 ? "DOMAIN" : category == 0 ? "PUBLIC" : "UNKNOWN", addresses);
                }).Take(32).ToArray();
        } catch { return []; }
        finally { if (manager != null) Marshal.ReleaseComObject(manager); }
    }
    public static bool IsPrivate(IPAddress address) {
        byte[] bytes = address.GetAddressBytes();
        return bytes.Length == 4 ? bytes[0] == 10 || bytes[0] == 172 && bytes[1] is >= 16 and <= 31 || bytes[0] == 192 && bytes[1] == 168
            : bytes.Length == 16 && (bytes[0] & 0xfe) == 0xfc;
    }
}
