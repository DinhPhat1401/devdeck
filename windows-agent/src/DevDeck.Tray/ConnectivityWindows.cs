using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

internal sealed class AgentOwnerClient : IDisposable
{
    private readonly HttpClient _http;
    internal readonly int UsbPort;
    internal AgentOwnerClient(string dataRoot) {
        using var config = JsonDocument.Parse(File.ReadAllText(Path.Combine(dataRoot, "production.json")));
        int port = config.RootElement.GetProperty("agentPort").GetInt32(); UsbPort = config.RootElement.GetProperty("usbPort").GetInt32();
        if (port is < 1024 or > 65535 || UsbPort is < 1024 or > 65535) throw new InvalidDataException();
        using var secrets = JsonDocument.Parse(File.ReadAllText(Path.Combine(dataRoot, "secrets.dpapi.json")));
        byte[] plain = ProtectedData.Unprotect(Convert.FromHexString(secrets.RootElement.GetProperty("agent").GetString()!), null, DataProtectionScope.CurrentUser);
        try {
            _http = new HttpClient(new HttpClientHandler { UseProxy = false, AllowAutoRedirect = false }) { BaseAddress = new Uri($"http://127.0.0.1:{port}/internal/"), Timeout = TimeSpan.FromSeconds(25) };
            _http.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", Encoding.Unicode.GetString(plain));
        } finally { CryptographicOperations.ZeroMemory(plain); }
    }
    internal async Task<JsonElement> Call(string path, object? body = null) {
        using var request = new HttpRequestMessage(body == null ? HttpMethod.Get : HttpMethod.Post, path);
        if (body != null) request.Content = JsonContent.Create(body);
        using var reply = await _http.SendAsync(request); reply.EnsureSuccessStatusCode();
        using var json = JsonDocument.Parse(await reply.Content.ReadAsStringAsync()); return json.RootElement.Clone();
    }
    public void Dispose() => _http.Dispose();
}

internal sealed class UsbRegistrationWindow : DeckForm
{
    private readonly AgentOwnerClient _agent;
    private readonly ComboBox _devices = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 450, DisplayMember = "Name" };
    private readonly Label _status = new() { AutoSize = true, MaximumSize = new Size(520, 0) };
    private sealed record Device(string Serial, string Name);
    internal UsbRegistrationWindow(string dataRoot) {
        _agent = new AgentOwnerClient(dataRoot); Text = "DEVDECK · USB connection"; Width = 720; Height = 620;
        var panel = DeckUi.Page(this,"CONNECTION / USB","Connect your phone.","Use a data cable, unlock Android and approve USB debugging for this computer. Choose the physical phone yourself; registration never happens automatically.");
        DeckUi.Field(panel,"Available USB phones",_devices,"Your selection authorizes the Agent-managed reverse tunnel. It does not grant Controller access; complete secure pairing separately.");
        var actions=DeckUi.Actions(panel);
        var approve = new Button { Text = "Approve selected USB phone", AutoSize = true, Tag = "primary",Enabled=false }; actions.Controls.Add(approve);
        var refresh = new Button { Text="Refresh phones",AutoSize=true };actions.Controls.Add(refresh);
        var disable = new Button { Text = "Disable automatic USB restoration", AutoSize = true }; panel.Controls.Add(disable); panel.Controls.Add(_status);
        DeckUi.CloseButton(this,panel);
        _devices.SelectedIndexChanged+=(_,_)=>approve.Enabled=_devices.SelectedItem is Device;
        async Task LoadDevices() {
            refresh.Enabled=approve.Enabled=disable.Enabled=_devices.Enabled=false;_status.Text="Checking authorized USB devices…";
            try {
                var entries = await _agent.Call("adb/devices");
                if(IsDisposed)return;
                _devices.Items.Clear();
                foreach (var item in entries.EnumerateArray()) if (item.GetProperty("state").GetString() == "device")
                    _devices.Items.Add(new Device(item.GetProperty("serial").GetString()!, item.GetProperty("model").GetString()!));
                // Deliberately leave SelectedIndex at -1 even if exactly one phone is connected.
                _status.Text = _devices.Items.Count==0?"No authorized phone found. Check the data cable, RSA prompt, Platform Tools and the phone manufacturer's USB driver. Then refresh.":"Choose your phone above, then approve registration. No device has been selected for you.";
            } catch (Exception) { _status.Text = "Agent or ADB unavailable. Start DEVDECK and configure Platform Tools."; }
            finally { if(!IsDisposed){refresh.Enabled=disable.Enabled=_devices.Enabled=true;approve.Enabled=_devices.SelectedItem is Device;} }
        }
        Shown += async (_, _) => await LoadDevices();refresh.Click+=async (_,_)=>await LoadDevices();
        approve.Click += async (_, _) => {
            if (_devices.SelectedItem is not Device device) return;
            approve.Enabled = false;
            refresh.Enabled=disable.Enabled=_devices.Enabled=false;
            try { var result = await _agent.Call("adb/register", new { serial = device.Serial, devicePort = _agent.UsbPort, hostPort = _agent.UsbPort }); _status.Text = result.GetProperty("state").GetString() + ". Host TLS and controller authentication are checked separately."; }
            catch (Exception) { _status.Text = "Registration unconfirmed. Check ownership conflicts, USB authorization and Agent logs."; }
            finally { if(!IsDisposed){refresh.Enabled=disable.Enabled=_devices.Enabled=true;approve.Enabled = _devices.SelectedItem is Device;} }
        };
        disable.Click += async (_, _) => {
            refresh.Enabled=disable.Enabled=approve.Enabled=_devices.Enabled=false;
            try { await _agent.Call("adb/disconnect", new { }); _status.Text = "Restoration disabled. Only verified owned mappings may be removed."; }
            catch (Exception) { _status.Text = "Disabling USB restoration was not confirmed."; }
            finally { if(!IsDisposed){refresh.Enabled=disable.Enabled=_devices.Enabled=true;approve.Enabled=_devices.SelectedItem is Device;} }
        };
        FormClosed += (_, _) => _agent.Dispose();
    }
}

internal sealed class LanConfigurationWindow : DeckForm
{
    private readonly OwnerClient _owner;
    private readonly ComboBox _interfaces = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 470, DisplayMember = "Name" };
    private readonly Label _status = new() { AutoSize = true, MaximumSize = new Size(530, 0) };
    private sealed record Interface(string Id, string Name);
    internal LanConfigurationWindow(string dataRoot) {
        _owner = new OwnerClient(dataRoot); Text = "DEVDECK · Private Wi-Fi"; Width = 720; Height = 640;
        var panel = DeckUi.Page(this,"CONNECTION / PRIVATE WI-FI","Choose where to connect.","USB-only keeps LAN disabled. For Wi-Fi, explicitly approve a Windows PRIVATE adapter. HTTPS and the paired Host identity remain required.");
        DeckUi.Field(panel,"Private network adapter",_interfaces,"Public and unknown networks are excluded. Firewall setup is a separate owner action; DEVDECK never disables Windows Firewall.");
        var enable = new Button { Text = "Enable selected private interface", AutoSize = true, Tag = "primary",Enabled=false }; panel.Controls.Add(enable);
        var disable = new Button { Text = "USB only · disable LAN", AutoSize = true }; panel.Controls.Add(disable);
        var refresh=new Button { Text="Refresh network status",AutoSize=true };panel.Controls.Add(refresh);panel.Controls.Add(_status);DeckUi.CloseButton(this,panel);
        _interfaces.SelectedIndexChanged+=(_,_)=>enable.Enabled=_interfaces.SelectedItem is Interface;
        refresh.Click+=async (_,_)=>{refresh.Enabled=enable.Enabled=disable.Enabled=_interfaces.Enabled=false;try{await RefreshStatus();}finally{if(!IsDisposed){refresh.Enabled=disable.Enabled=_interfaces.Enabled=true;enable.Enabled=_interfaces.SelectedItem is Interface;}}};
        Shown += async (_, _) => await RefreshStatus();
        enable.Click += async (_, _) => {
            if (_interfaces.SelectedItem is not Interface nic) return;
            enable.Enabled=disable.Enabled=false;
            _interfaces.Enabled=refresh.Enabled=false;
            try { await _owner.Call("lan", HttpMethod.Put, new { enabled = true, interfaceId = nic.Id }); _status.Text = "Change scheduled. Reopen this window to verify the actual listener and discovery status."; }
            catch (Exception) { _status.Text = "LAN approval failed. Verify the network is classified PRIVATE and TLS setup is valid."; }
            finally { if(!IsDisposed){enable.Enabled=_interfaces.SelectedItem is Interface;disable.Enabled=_interfaces.Enabled=refresh.Enabled=true;} }
        };
        disable.Click += async (_, _) => {
            enable.Enabled=disable.Enabled=false;
            _interfaces.Enabled=refresh.Enabled=false;
            try { await _owner.Call("lan", HttpMethod.Put, new { enabled = false, interfaceId = "" }); _status.Text = "LAN disable scheduled; USB TLS remains independent. Reopen to verify."; }
            catch (Exception) { _status.Text = "LAN disable was not confirmed."; }
            finally { if(!IsDisposed){enable.Enabled=_interfaces.SelectedItem is Interface;disable.Enabled=_interfaces.Enabled=refresh.Enabled=true;} }
        };
        FormClosed += (_, _) => _owner.Dispose();
    }
    private async Task RefreshStatus() {
        try {
            var data = await _owner.Call("lan"); _interfaces.Items.Clear();
            foreach (var nic in data.GetProperty("interfaces").EnumerateArray()) if (nic.GetProperty("category").GetString() == "PRIVATE")
                _interfaces.Items.Add(new Interface(nic.GetProperty("id").GetString()!, nic.GetProperty("name").GetString()!));
            var status = data.GetProperty("status");
            _status.Text = status.GetProperty("reason").GetString() + "\n" + status.GetProperty("hostname").GetString() + " · " + status.GetProperty("address").GetString();
        } catch (Exception) { _status.Text = "Host/Agent unavailable. LAN fails closed when private network status cannot be verified."; }
    }
}
