using System.Diagnostics;
using System.Text.Json;

internal static class Program
{
    [STAThread]
    private static void Main(string[] args)
    {
        bool autostart = false;
        string data = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "DEVDECK", "production");
        for (int i = 0; i < args.Length; i++) {
            if (args[i] == "--autostart") autostart = true;
            else if (args[i] == "--data-root" && i + 1 < args.Length) data = Path.GetFullPath(args[++i]);
            else return;
        }
        using var mutex = new Mutex(true, "Local\\DEVDECK.Tray." + Environment.UserName, out bool owner);
        if (!Environment.UserInteractive) return;
        string activationName="Local\\DEVDECK.OpenHost."+System.Security.Principal.WindowsIdentity.GetCurrent().User!.Value;
        if(!owner) {
            if(autostart)return;
            // This event can only open the existing local window; it carries no commands/data.
            try { using var signal=EventWaitHandle.OpenExisting(activationName);signal.Set(); }catch(WaitHandleCannotBeOpenedException) { }catch(UnauthorizedAccessException) { }
            return;
        }
        using var activation=new EventWaitHandle(false,EventResetMode.AutoReset,activationName);
        ApplicationConfiguration.Initialize();
        UiLanguage.Configure(Path.Combine(data,"ui-language.json"));
        using var tray = new HostTray(data, autostart,activation);
        Application.Run(tray);
    }
}

internal sealed class HostTray : ApplicationContext
{
    private readonly string _root = Path.GetFullPath(Path.Combine(AppContext.BaseDirectory, ".."));
    private readonly string _data;
    private readonly NotifyIcon _icon;
    private readonly ToolStripMenuItem _state = new("Stopped") { Enabled = false };
    private readonly System.Windows.Forms.Timer _timer = new() { Interval = 5000 };
    private readonly Icon _brand = DeckTheme.LoadIcon();
    private bool _busy;
    private HostWindow? _host;
    private readonly Control _dispatch=new();
    private readonly RegisteredWaitHandle _activation;

    internal HostTray(string dataRoot, bool autostart,EventWaitHandle activation)
    {
        _data = dataRoot;
        _dispatch.CreateControl();
        _activation=ThreadPool.RegisterWaitForSingleObject(activation,(_,_)=>{
            if(!_dispatch.IsDisposed)try{_dispatch.BeginInvoke((Action)(()=>_ = ShowHost()));}catch(InvalidOperationException) { }
        },null,Timeout.Infinite,false);
        var menu = new ContextMenuStrip { Font=DeckTheme.BodyFont,ShowImageMargin=false };
        menu.Items.Add(_state);
        var languageMenu=new ToolStripMenuItem("Language / Ngôn ngữ");
        var english=new ToolStripMenuItem("English");var vietnamese=new ToolStripMenuItem("Tiếng Việt");
        void UpdateLanguage(){english.Checked=UiLanguage.Language=="en";vietnamese.Checked=UiLanguage.Language=="vi";}
        void SelectLanguage(string code){if(!UiLanguage.Change(code))UiDialogs.Show("Language changed for this session. Preferences could not be saved.");}
        english.Click+=(_,_)=>SelectLanguage("en");vietnamese.Click+=(_,_)=>SelectLanguage("vi");
        languageMenu.DropDownItems.Add(english);languageMenu.DropDownItems.Add(vietnamese);menu.Items.Add(languageMenu);
        UiLanguage.Changed+=UpdateLanguage;languageMenu.Disposed+=(_,_)=>UiLanguage.Changed-=UpdateLanguage;UpdateLanguage();
        Add(menu, "Open DEVDECK Host", ShowHost);
        menu.Items.Add(new ToolStripSeparator());
        Add(menu, "Setup / Compatibility", ShowSetup);
        Add(menu, "Approved Applications", () => { try { using var window = new ApplicationsWindow(_data); window.ShowDialog(); } catch (Exception) { UiDialogs.Show("Start Host first."); } return Task.CompletedTask; });
        Add(menu, "Start DEVDECK", () => Run("start", false));
        Add(menu, "Stop DEVDECK", () => Run("stop", false));
        Add(menu, "Restart DEVDECK", () => Run("restart", false));
        Add(menu, "Open Dashboard", ShowBrowserAccess);
        menu.Items.Add(new ToolStripSeparator());
        Add(menu, "Pair Android Device", () => ShowOwnerWindow(true));
        Add(menu, "Trusted Devices", () => ShowOwnerWindow(false));
        Add(menu, "Register USB Phone", () => ShowConnectivityWindow(false));
        Add(menu, "Private LAN / USB Only", () => ShowConnectivityWindow(true));
        Add(menu, "Connection Status", () => Run("status", true));
        Add(menu, "Resource Usage", () => Run("diagnostics", true));
        menu.Items.Add(new ToolStripSeparator());
        var monitoring = new ToolStripMenuItem("Monitoring Mode");
        foreach (var mode in new[] { "AUTO", "ACTIVE", "ECO", "STANDBY", "PAUSED" })
            Add(monitoring.DropDown, mode, () => Run("monitor", false, "-Mode", mode));
        menu.Items.Add(monitoring);
        Add(menu, "Pause Monitoring", () => Run("monitor", false, "-Mode", "PAUSED"));
        Add(menu, "Resume Monitoring", () => Run("monitor", false, "-Mode", "AUTO"));
        Add(menu, "Settings", () => OpenPage("/settings"));
        var startup = new ToolStripMenuItem("Start with Windows");
        foreach (var item in new[] { "Install", "Enable", "Disable", "Remove", "Status" })
            Add(startup.DropDown, item, () => Run("autostart", true, "-Action", item));
        menu.Items.Add(startup);
        Add(menu, "Open Logs", () => Open(Path.Combine(_data, "logs")));
        menu.Items.Add(new ToolStripSeparator());
        Add(menu, "Exit DEVDECK", async () =>
        {
            if (await Run("stop", false)) ExitThread();
        });

        _icon = new NotifyIcon { Icon = _brand, Text = "DEVDECK", Visible = true, ContextMenuStrip = menu };
        foreach(ToolStripItem item in menu.Items)UiLanguage.Bind(item);
        _icon.DoubleClick += (_, _) => _ = ShowHost();
        menu.Opening += (_, _) => Refresh();
        _timer.Tick += (_, _) => Refresh();
        _timer.Start();
        Refresh();
        {
            EventHandler? boot = null;
            boot = async (_, _) => {
                Application.Idle -= boot;
                if (!File.Exists(Path.Combine(_data,"onboarding.json"))) { await ShowSetup();await ShowHost(); }
                else if (autostart && (RuntimeState.Read(_data) is "Stopped" or "Status unavailable")) await Run("start", false);
                else if(!autostart)await ShowHost();
            };
            Application.Idle += boot;
        }
    }

    private Task ShowHost() {
        if(_host is { IsDisposed:false }) { _host.WindowState=FormWindowState.Normal;_host.Activate();return Task.CompletedTask; }
        _host=new HostWindow(_data,async command=>{
            switch(command) {
                case "setup": await ShowSetup();break;
                case "pair": await ShowOwnerWindow(true);break;
                case "devices": await ShowOwnerWindow(false);break;
                case "usb": await ShowConnectivityWindow(false);break;
                case "lan": await ShowConnectivityWindow(true);break;
                case "apps": using(var window=new ApplicationsWindow(_data))window.ShowDialog(_host);break;
                case "dashboard": await ShowBrowserAccess();break;
                case "logs": await Open(Path.Combine(_data,"logs"));break;
                case "start": case "stop": case "restart": await Run(command,false);break;
            }
        });
        _host.FormClosed+=(_,_)=>_host=null;
        _host.Show();return Task.CompletedTask;
    }

    private Task ShowSetup() { using var window = new FirstRunWindow(_data, (script, show, args) => Run(script, show, args)); window.ShowDialog(); return Task.CompletedTask; }
    private Task ShowBrowserAccess() {
        try { using var window=new BrowserAccessWindow(_data,()=>OpenPage("/settings"));window.ShowDialog(_host); }
        catch(Exception) { UiDialogs.Show("Local browser access is unavailable. Initialize and start Host, then try again.","DEVDECK"); }
        return Task.CompletedTask;
    }

    private Task ShowConnectivityWindow(bool lan) {
        try { using Form window = lan ? new LanConfigurationWindow(_data) : new UsbRegistrationWindow(_data); window.ShowDialog(); }
        catch (Exception) { UiDialogs.Show("Start DEVDECK as this Windows user and verify setup.", "DEVDECK"); }
        return Task.CompletedTask;
    }
    private Task ShowOwnerWindow(bool pair) {
        try { using Form window = pair ? new PairingWindow(_data) : new TrustedDevicesWindow(_data); window.ShowDialog(); }
        catch (Exception) { UiDialogs.Show("Owner management unavailable. Run setup as this Windows user first.", "DEVDECK"); }
        return Task.CompletedTask;
    }
    private static void Add(ToolStripDropDown menu, string label, Func<Task> action) =>
        menu.Items.Add(label, null, async (_, _) => await action());

    private void Refresh()
    {
        _state.Text = RuntimeState.Read(_data);
        _icon.Text = "DEVDECK · " + _state.Text;
    }

    private async Task<bool> Run(string script, bool show, params string[] args)
    {
        if (_busy) return false;
        _busy = true;
        try
        {
            var start = new ProcessStartInfo("pwsh.exe") {
                WorkingDirectory = _root, UseShellExecute = false, CreateNoWindow = true,
                RedirectStandardOutput = true, RedirectStandardError = true
            };
            foreach (var arg in new[] {"-NoProfile", "-NonInteractive", "-File",
                         Path.Combine(_root,"scripts",script + ".ps1"), "-DataRoot", _data}.Concat(args))
                start.ArgumentList.Add(arg);
            using var process = Process.Start(start) ?? throw new InvalidOperationException();
            var stdout = process.StandardOutput.ReadToEndAsync();
            var stderr = process.StandardError.ReadToEndAsync();
            await process.WaitForExitAsync();
            var message = (await stdout).Trim();
            _ = await stderr;
            if (process.ExitCode != 0)
            {
                UiDialogs.Show("The operation did not complete. See the DEVDECK logs.", "DEVDECK");
                return false;
            }
            if (show) UiDialogs.Show(message.Length > 0 ? message : "Done.", "DEVDECK");
            return true;
        }
        catch (System.ComponentModel.Win32Exception) { UiDialogs.Show("Install PowerShell 7.4 or later (pwsh.exe), then retry. Windows PowerShell 5.1 is not supported.", "DEVDECK"); return false; }
        catch (Exception) { UiDialogs.Show("DEVDECK could not run the operation. Verify PowerShell 7.4+ and inspect the startup logs.", "DEVDECK"); return false; }
        finally { _busy = false; Refresh(); }
    }

    private Task OpenPage(string page)
    {
        try
        {
            using var config = JsonDocument.Parse(File.ReadAllText(Path.Combine(_data,"production.json")));
            int port = config.RootElement.GetProperty("httpPort").GetInt32();
            if (port is < 1024 or > 65535) return Task.CompletedTask;
            return Open("http://127.0.0.1:" + port + page);
        }
        catch (Exception) { UiDialogs.Show("Run setup.ps1 -Production first.", "DEVDECK"); return Task.CompletedTask; }
    }

    private static Task Open(string target)
    {
        try { Process.Start(new ProcessStartInfo(target) { UseShellExecute = true })?.Dispose(); }
        catch (Exception) { UiDialogs.Show("The requested location is unavailable.", "DEVDECK"); }
        return Task.CompletedTask;
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing) { _activation.Unregister(null);_dispatch.Dispose();_host?.Dispose(); _timer.Dispose(); _icon.Visible = false; _icon.ContextMenuStrip?.Dispose(); _icon.Dispose(); _brand.Dispose(); }
        base.Dispose(disposing);
    }
}
