using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using QRCoder;

internal sealed class OwnerClient : IDisposable
{
    private readonly HttpClient _http;
    internal OwnerClient(string dataRoot)
    {
        using var config = JsonDocument.Parse(File.ReadAllText(Path.Combine(dataRoot, "production.json")));
        int port = config.RootElement.GetProperty("httpPort").GetInt32();
        if (port is < 1024 or > 65535) throw new InvalidDataException("Invalid management port");
        using var secrets = JsonDocument.Parse(File.ReadAllText(Path.Combine(dataRoot, "secrets.dpapi.json")));
        byte[] protectedBytes = Convert.FromHexString(secrets.RootElement.GetProperty("operator").GetString()!);
        byte[] plain = ProtectedData.Unprotect(protectedBytes, null, DataProtectionScope.CurrentUser);
        try {
            _http = new HttpClient(new HttpClientHandler { UseProxy = false, AllowAutoRedirect = false }) {
                BaseAddress = new Uri($"http://127.0.0.1:{port}"), Timeout = TimeSpan.FromSeconds(4) };
            _http.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", Encoding.Unicode.GetString(plain));
        } finally { CryptographicOperations.ZeroMemory(plain); }
    }
    internal async Task<JsonElement> Call(string path, HttpMethod? method = null, object? body = null)
    {
        using var request = new HttpRequestMessage(method ?? HttpMethod.Get, "/api/v1/local/" + path);
        if (body != null) request.Content = JsonContent.Create(body);
        using var response = await _http.SendAsync(request);
        response.EnsureSuccessStatusCode();
        using var document = JsonDocument.Parse(await response.Content.ReadAsStringAsync());
        return document.RootElement.GetProperty("data").Clone();
    }
    public void Dispose() => _http.Dispose();
}

internal sealed class PairingWindow : Form
{
    private readonly OwnerClient _owner;
    private readonly Label _status = new() { AutoSize = true, MaximumSize = new Size(540, 0) };
    private readonly PictureBox _qr = new() { Width = 360, Height = 360, SizeMode = PictureBoxSizeMode.Zoom };
    private readonly ComboBox _profile = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 210 };
    private readonly Button _approve = new() { Text = "Approve matching phone", AutoSize = true, Enabled = false };
    private readonly Button _reject = new() { Text = "Reject", AutoSize = true, Enabled = false };
    private readonly System.Windows.Forms.Timer _timer = new() { Interval = 1000 };
    private string? _request;
    private readonly TextBox _payload = new() { Multiline = true, ReadOnly = true, Width = 520, Height = 90, Visible = false, ScrollBars = ScrollBars.Vertical };
    private DateTimeOffset _expires;
    private bool _polling;
    internal PairingWindow(string dataRoot)
    {
        _owner = new OwnerClient(dataRoot);
        Text = "DEVDECK · Pair Android"; Width = 600; Height = 640; StartPosition = FormStartPosition.CenterScreen;
        var layout = new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true, Padding = new Padding(16) };
        Controls.Add(layout);
        layout.Controls.Add(new Label { Text = "Scan this QR on your phone. Approve only when both verification values match.", AutoSize = true, MaximumSize = new Size(540, 0) });
        layout.Controls.Add(_qr); layout.Controls.Add(_status);
        var manual = new CheckBox { Text = "Show one-time payload for trusted manual transfer", AutoSize = true };
        layout.Controls.Add(manual); layout.Controls.Add(_payload);
        manual.CheckedChanged += (_, _) => _payload.Visible = manual.Checked;
        _profile.Items.AddRange(["MONITOR_ONLY", "BASIC_CONTROL", "FULL_CONTROL"]); _profile.SelectedIndex = 0;
        layout.Controls.Add(_profile); layout.Controls.Add(_approve); layout.Controls.Add(_reject);
        _approve.Click += async (_, _) => await Decide(true);
        _reject.Click += async (_, _) => await Decide(false);
        Shown += async (_, _) => {
            try {
                var payload = await _owner.Call("pairing/open", HttpMethod.Post);
                _payload.Text = payload.GetRawText();
                _expires = payload.GetProperty("expiresAt").GetDateTimeOffset();
                byte[] bytes = PngByteQRCodeHelper.GetQRCode(payload.GetRawText(), QRCodeGenerator.ECCLevel.Q, 8);
                using var stream = new MemoryStream(bytes);
                using var bitmap = Image.FromStream(stream);
                _qr.Image = new Bitmap(bitmap);
                _timer.Start(); await Poll();
            } catch (Exception) { _status.Text = "Could not open pairing. Start DEVDECK and run production certificate setup first."; }
        };
        _timer.Tick += async (_, _) => await Poll();
        FormClosed += async (_, _) => {
            _timer.Stop();
            try { await _owner.Call("pairing/cancel", HttpMethod.Post); } catch (Exception) { }
            _owner.Dispose(); _timer.Dispose(); _qr.Image?.Dispose(); _payload.Clear();
        };
    }
    private async Task Poll()
    {
        if (_polling || IsDisposed) return; _polling = true;
        try {
            int seconds = Math.Max(0, (int)(_expires - DateTimeOffset.UtcNow).TotalSeconds);
            if (seconds == 0) { _status.Text = "Pairing expired. Close and reopen to try again."; _approve.Enabled = _reject.Enabled = false; _timer.Stop(); _qr.Visible = false; _payload.Clear(); return; }
            var pending = await _owner.Call("pairing/pending");
            if (pending.ValueKind == JsonValueKind.Null) { _status.Text = $"Waiting for phone · {seconds}s remaining"; return; }
            _request = pending.GetProperty("requestId").GetString();
            string state = pending.GetProperty("state").GetString()!;
            _status.Text = $"{pending.GetProperty("deviceName").GetString()} · {state} · {seconds}s\nRequested: {pending.GetProperty("requestedProfile").GetString()}\nTime: {pending.GetProperty("requestedAt").GetDateTimeOffset():T}\nCompare: {pending.GetProperty("verification").GetString()}";
            _approve.Enabled = _reject.Enabled = state == "PENDING";
            if (state != "PENDING") _qr.Visible = false;
        } catch (Exception) { _status.Text = "Host unavailable. Approval was not confirmed."; _approve.Enabled = false; }
        finally { _polling = false; }
    }
    private async Task Decide(bool approve)
    {
        if (_request == null) return;
        _approve.Enabled = _reject.Enabled = false;
        try { await _owner.Call($"pairing/{_request}/decision", HttpMethod.Post, new { approve, profile = _profile.SelectedItem!.ToString() }); await Poll(); }
        catch (Exception) { _status.Text = "Decision not confirmed. Check Host connection."; }
    }
}

internal sealed class TrustedDevicesWindow : Form
{
    private readonly OwnerClient _owner;
    private readonly ListBox _devices = new() { Dock = DockStyle.Top, Height = 240, DisplayMember = "Name" };
    private readonly ComboBox _profile = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 200 };
    private sealed record Item(string Id, string Name);
    internal TrustedDevicesWindow(string dataRoot)
    {
        _owner = new OwnerClient(dataRoot); Text = "DEVDECK · Trusted devices"; Width = 600; Height = 380;
        Controls.Add(_devices);
        var actions = new FlowLayoutPanel { Dock = DockStyle.Bottom, Height = 70 };
        _profile.Items.AddRange(["MONITOR_ONLY", "BASIC_CONTROL", "FULL_CONTROL"]); _profile.SelectedIndex = 0; actions.Controls.Add(_profile);
        var save = new Button { Text = "Apply profile", AutoSize = true }; var revoke = new Button { Text = "Revoke device", AutoSize = true };
        actions.Controls.Add(save); actions.Controls.Add(revoke); Controls.Add(actions);
        Shown += async (_, _) => await RefreshDevices();
        save.Click += async (_, _) => {
            if (_devices.SelectedItem is not Item device) return;
            try { await _owner.Call($"devices/{device.Id}/profile", HttpMethod.Put, new { profile = _profile.SelectedItem!.ToString() }); await RefreshDevices(); }
            catch (Exception) { MessageBox.Show("Permission change was not confirmed."); }
        };
        revoke.Click += async (_, _) => {
            if (_devices.SelectedItem is not Item device || MessageBox.Show("Revoke this controller on all transports?", "DEVDECK", MessageBoxButtons.YesNo) != DialogResult.Yes) return;
            try { await _owner.Call($"devices/{device.Id}/revoke", HttpMethod.Post); await RefreshDevices(); }
            catch (Exception) { MessageBox.Show("Revocation was not confirmed."); }
        };
        FormClosed += (_, _) => _owner.Dispose();
    }
    private async Task RefreshDevices()
    {
        try { var data = await _owner.Call("devices"); _devices.Items.Clear(); foreach (var device in data.EnumerateArray())
            _devices.Items.Add(new Item(device.GetProperty("id").GetString()!, $"{device.GetProperty("name").GetString()} · {device.GetProperty("profile").GetString()}")); }
        catch (Exception) { MessageBox.Show("Host unavailable."); }
    }
}
