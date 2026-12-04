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

internal sealed class PairingWindow : DeckForm
{
    private readonly OwnerClient _owner;
    private readonly Label _status = new() { AutoSize = true, MaximumSize = new Size(540, 0) };
    private readonly PictureBox _qr = new() { Width = 360, Height = 360, SizeMode = PictureBoxSizeMode.Zoom,Visible=false };
    private readonly Label _qrHint=new() { Dock=DockStyle.Fill,TextAlign=ContentAlignment.MiddleCenter,Text="QR not ready\n\nStart Host and check its TLS configuration.\nNo pairing session is confirmed.",Tag="section" };
    private readonly ComboBox _profile = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 210 };
    private readonly Button _approve = new() { Text = "Approve matching phone", AutoSize = true, Enabled = false, Tag = "primary" };
    private readonly Button _reject = new() { Text = "Reject", AutoSize = true, Enabled = false };
    private readonly System.Windows.Forms.Timer _timer = new() { Interval = 1000 };
    private string? _request;
    private readonly TextBox _payload = new() { Multiline = true, ReadOnly = true, Width = 520, Height = 90, Visible = false, ScrollBars = ScrollBars.Vertical };
    private DateTimeOffset _expires;
    private bool _polling;
    private bool _deciding;
    internal PairingWindow(string dataRoot)
    {
        _owner = new OwnerClient(dataRoot);
        Text = "DEVDECK · Pair Android"; Width = 820; Height = 840;
        var frame=new TableLayoutPanel { Dock=DockStyle.Fill,ColumnCount=1,RowCount=3,Padding=new Padding(24) };
        frame.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,100));
        frame.RowStyles.Add(new RowStyle(SizeType.AutoSize));frame.RowStyles.Add(new RowStyle(SizeType.Percent,100));frame.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        Controls.Add(frame);
        var heading=new FlowLayoutPanel { AutoSize=true,Dock=DockStyle.Fill,FlowDirection=FlowDirection.TopDown,WrapContents=false };
        DeckUi.Header(heading,"SECURE PAIRING","Pair your Controller.","1. Scan the QR on Android. 2. Compare the verification values. 3. Approve the matching phone here. Scanning alone never grants control.");frame.Controls.Add(heading,0,0);
        var body=new TableLayoutPanel { Dock=DockStyle.Fill,ColumnCount=2,RowCount=1 };
        body.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,50));body.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,50));
        frame.Controls.Add(body,0,1);
        var qrPanel=new Panel { Dock=DockStyle.Fill };qrPanel.Controls.Add(_qrHint);qrPanel.Controls.Add(_qr);
        _qr.Dock=DockStyle.Fill;body.Controls.Add(qrPanel,0,0);
        var layout = new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true,Padding=new Padding(16,0,0,0) };
        body.Controls.Add(layout,1,0);
        DeckUi.Section(layout,"Check before approving","The phone name and verification value appear here after scanning. Approve only the device in your hands.");
        layout.Controls.Add(_status);
        var manual = new CheckBox { Text = "Show one-time payload", AutoSize = true };
        layout.Controls.Add(manual); layout.Controls.Add(_payload);
        manual.CheckedChanged += (_, _) => _payload.Visible = manual.Checked;
        _profile.Items.AddRange(["MONITOR_ONLY", "BASIC_CONTROL", "FULL_CONTROL"]); _profile.SelectedIndex = 0;
        var footer=new FlowLayoutPanel { AutoSize=true,Dock=DockStyle.Fill,FlowDirection=FlowDirection.TopDown,WrapContents=false };
        frame.Controls.Add(footer,0,2);
        DeckUi.Field(footer,"Permissions for this Controller",_profile,"Read-only by default. Full control never grants Host administration.");
        var actions=DeckUi.Actions(footer);actions.Controls.Add(_approve);actions.Controls.Add(_reject);DeckUi.CloseButton(this,actions);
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
                _qr.Visible=true;
                _qrHint.Visible=false;_qr.BringToFront();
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
            if (seconds == 0) { _status.Text = "Pairing expired. Close and reopen to try again."; _approve.Enabled = _reject.Enabled = false; _timer.Stop(); _qr.Visible = false;_qrHint.Text="Session expired\n\nClose and reopen pairing for a new QR.";_qrHint.Visible=true; _payload.Clear(); return; }
            var pending = await _owner.Call("pairing/pending");
            if(IsDisposed)return;
            if (pending.ValueKind == JsonValueKind.Null) { _request=null;_approve.Enabled=_reject.Enabled=false;_status.Text = $"Waiting for phone · {seconds}s remaining"; return; }
            _request = pending.GetProperty("requestId").GetString();
            string state = pending.GetProperty("state").GetString()!;
            _status.Text = $"{pending.GetProperty("deviceName").GetString()} · {state} · {seconds}s\nRequested: {pending.GetProperty("requestedProfile").GetString()}\nTime: {pending.GetProperty("requestedAt").GetDateTimeOffset():T}\nCompare: {pending.GetProperty("verification").GetString()}";
            _approve.Enabled = _reject.Enabled = state == "PENDING" && !_deciding;
            if (state != "PENDING") _qr.Visible = false;
        } catch (Exception) { if(!IsDisposed){_status.Text = "Host unavailable. Approval was not confirmed."; _approve.Enabled = _reject.Enabled = false;} }
        finally { _polling = false; }
    }
    private async Task Decide(bool approve)
    {
        if (_request == null || _deciding) return;
        _deciding=true;
        _approve.Enabled = _reject.Enabled = false;
        try { await _owner.Call($"pairing/{_request}/decision", HttpMethod.Post, new { approve, profile = _profile.SelectedItem!.ToString() }); await Poll(); }
        catch (Exception) { _status.Text = "Decision not confirmed. Check Host connection."; }
        finally { _deciding=false; }
    }
}

internal sealed class TrustedDevicesWindow : DeckForm
{
    private readonly OwnerClient _owner;
    private readonly ListBox _devices = new() { Dock = DockStyle.Top, Height = 240, DisplayMember = "Name" };
    private readonly ComboBox _profile = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 200 };
    private sealed record Item(string Id, string Name,string Profile);
    internal TrustedDevicesWindow(string dataRoot)
    {
        _owner = new OwnerClient(dataRoot); Text = "DEVDECK · Trusted devices"; Width = 740; Height = 740;
        var page=DeckUi.Page(this,"SECURITY / TRUSTED DEVICES","You decide who connects.","Select a Controller to review its current permissions or revoke access across USB and Wi-Fi. Discovery and USB registration do not create trust.");
        _devices.Dock=DockStyle.None;DeckUi.Field(page,"Authorized client records",_devices);
        _profile.Items.AddRange(["MONITOR_ONLY", "BASIC_CONTROL", "FULL_CONTROL"]); _profile.SelectedIndex = 0;
        DeckUi.Field(page,"Permission profile",_profile,"Changing permissions invalidates current grants. Full control never grants Host administration.");
        var actions = DeckUi.Actions(page);
        var save = new Button { Text = "Apply profile", AutoSize = true,Enabled=false }; var revoke = new Button { Text = "Revoke device", AutoSize = true,Enabled=false };
        var refresh=new Button { Text="Refresh devices",AutoSize=true };
        actions.Controls.Add(save); actions.Controls.Add(revoke);actions.Controls.Add(refresh);
        var status=DeckUi.Status(page,"Loading trusted devices…");DeckUi.CloseButton(this,page);
        _status=status;
        bool busy=false;
        async Task Work(Func<Task> operation) {
            if(busy)return;busy=true;actions.Enabled=_devices.Enabled=_profile.Enabled=false;
            try { await operation(); }
            finally { busy=false;if(!IsDisposed){actions.Enabled=_devices.Enabled=_profile.Enabled=true;save.Enabled=revoke.Enabled=_devices.SelectedItem is Item;} }
        }
        _devices.SelectedIndexChanged+=(_,_)=>{bool selected=_devices.SelectedItem is Item;save.Enabled=revoke.Enabled=selected;if(_devices.SelectedItem is Item item)_profile.SelectedItem=item.Profile;};
        refresh.Click+=async (_,_)=>await Work(RefreshDevices);
        Shown += async (_, _) => await Work(RefreshDevices);
        save.Click += async (_, _) => {
            if (_devices.SelectedItem is not Item device) return;
            await Work(async()=>{try { await _owner.Call($"devices/{device.Id}/profile", HttpMethod.Put, new { profile = _profile.SelectedItem!.ToString() }); await RefreshDevices(); }
            catch (Exception) { if(!IsDisposed)status.Text="Permission change not confirmed. Refresh the device list before trying again."; }});
        };
        revoke.Click += async (_, _) => {
            if (_devices.SelectedItem is not Item device || UiDialogs.Show(this,"Revoke this controller on all transports? It must be paired again to regain access.", "DEVDECK", MessageBoxButtons.YesNo,MessageBoxIcon.Warning,MessageBoxDefaultButton.Button2) != DialogResult.Yes) return;
            await Work(async()=>{try { await _owner.Call($"devices/{device.Id}/revoke", HttpMethod.Post); await RefreshDevices(); }
            catch (Exception) { if(!IsDisposed)status.Text="Revocation not confirmed. Check Host readiness and refresh; do not assume access was removed."; }});
        };
        FormClosed += (_, _) => _owner.Dispose();
    }
    private readonly Label _status;
    private async Task RefreshDevices()
    {
        try { _status.Text="Reading current permissions…";var data = await _owner.Call("devices");if(IsDisposed)return; _devices.Items.Clear(); foreach (var device in data.EnumerateArray())
            _devices.Items.Add(new Item(device.GetProperty("id").GetString()!, $"{device.GetProperty("name").GetString()} · {device.GetProperty("profile").GetString()}",device.GetProperty("profile").GetString()!));
            _status.Text=_devices.Items.Count==0?"No registered clients. Use Pair Android in DEVDECK Host to approve a Controller.":$"{_devices.Items.Count} client record(s). Select one to manage its permissions."; }
        catch (Exception) { if(!IsDisposed)_status.Text="Host unavailable. Start the Host, then refresh. No permission change was confirmed."; }
    }
}
