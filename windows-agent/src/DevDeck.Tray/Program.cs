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
        if (!owner || !Environment.UserInteractive) return;
        ApplicationConfiguration.Initialize();
        using var tray = new HostTray(data, autostart);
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
    private readonly Icon _brand = CreateIcon();
    private bool _busy;

    internal HostTray(string dataRoot, bool autostart)
    {
        _data = dataRoot;
        var menu = new ContextMenuStrip();
        menu.Items.Add(_state);
        Add(menu, "Setup / Compatibility", ShowSetup);
        Add(menu, "Approved Applications", () => { try { using var window = new ApplicationsWindow(_data); window.ShowDialog(); } catch (Exception) { MessageBox.Show("Start Host first."); } return Task.CompletedTask; });
        Add(menu, "Start DEVDECK", () => Run("start", false));
        Add(menu, "Stop DEVDECK", () => Run("stop", false));
        Add(menu, "Restart DEVDECK", () => Run("restart", false));
        Add(menu, "Open Dashboard", () => OpenPage("/"));
        Add(menu, "Pair Android Device", () => ShowOwnerWindow(true));
        Add(menu, "Trusted Devices", () => ShowOwnerWindow(false));
        Add(menu, "Register USB Phone", () => ShowConnectivityWindow(false));
        Add(menu, "Private LAN / USB Only", () => ShowConnectivityWindow(true));
        Add(menu, "Connection Status", () => Run("status", true));
        Add(menu, "Resource Usage", () => Run("diagnostics", true));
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
        Add(menu, "Exit DEVDECK", async () =>
        {
            if (await Run("stop", false)) ExitThread();
        });

        _icon = new NotifyIcon { Icon = _brand, Text = "DEVDECK", Visible = true, ContextMenuStrip = menu };
        _icon.DoubleClick += (_, _) => _ = OpenPage("/");
        menu.Opening += (_, _) => Refresh();
        _timer.Tick += (_, _) => Refresh();
        _timer.Start();
        Refresh();
        if (autostart || !File.Exists(Path.Combine(_data,"onboarding.json"))) {
            EventHandler? boot = null;
            boot = async (_, _) => {
                Application.Idle -= boot;
                if (!File.Exists(Path.Combine(_data,"onboarding.json"))) await ShowSetup();
                else if (autostart && (RuntimeState.Read(_data) is "Stopped" or "Status unavailable")) await Run("start", false);
            };
            Application.Idle += boot;
        }
    }

    private Task ShowSetup() { using var window = new FirstRunWindow(_data, (script, show, args) => Run(script, show, args)); window.ShowDialog(); return Task.CompletedTask; }

    private Task ShowConnectivityWindow(bool lan) {
        try { using Form window = lan ? new LanConfigurationWindow(_data) : new UsbRegistrationWindow(_data); window.ShowDialog(); }
        catch (Exception) { MessageBox.Show("Start DEVDECK as this Windows user and verify setup.", "DEVDECK"); }
        return Task.CompletedTask;
    }
    private Task ShowOwnerWindow(bool pair) {
        try { using Form window = pair ? new PairingWindow(_data) : new TrustedDevicesWindow(_data); window.ShowDialog(); }
        catch (Exception) { MessageBox.Show("Owner management unavailable. Run setup as this Windows user first.", "DEVDECK"); }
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
                MessageBox.Show("The operation did not complete. See the DEVDECK logs.", "DEVDECK");
                return false;
            }
            if (show) MessageBox.Show(message.Length > 0 ? message : "Done.", "DEVDECK");
            return true;
        }
        catch (System.ComponentModel.Win32Exception) { MessageBox.Show("Install PowerShell 7.4 or later (pwsh.exe), then retry. Windows PowerShell 5.1 is not supported.", "DEVDECK"); return false; }
        catch (Exception) { MessageBox.Show("DEVDECK could not run the operation. Verify PowerShell 7.4+ and inspect the startup logs.", "DEVDECK"); return false; }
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
        catch (Exception) { MessageBox.Show("Run setup.ps1 -Production first.", "DEVDECK"); return Task.CompletedTask; }
    }

    private static Task Open(string target)
    {
        try { Process.Start(new ProcessStartInfo(target) { UseShellExecute = true })?.Dispose(); }
        catch (Exception) { MessageBox.Show("The requested location is unavailable.", "DEVDECK"); }
        return Task.CompletedTask;
    }

    private static Icon CreateIcon()
    {
        using var image = new Bitmap(32, 32);
        using var graphics = Graphics.FromImage(image);
        graphics.Clear(Color.FromArgb(24, 45, 87));
        using var pen = new Pen(Color.DeepSkyBlue, 2);
        for (int row = 0; row < 2; row++)
            for (int column = 0; column < 2; column++) graphics.DrawRectangle(pen, 6 + column * 11, 6 + row * 11, 8, 8);
        var handle = image.GetHicon();
        try { using var original = Icon.FromHandle(handle); return (Icon)original.Clone(); }
        finally { DestroyIcon(handle); }
    }

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    private static extern bool DestroyIcon(IntPtr icon);

    protected override void Dispose(bool disposing)
    {
        if (disposing) { _timer.Dispose(); _icon.Visible = false; _icon.ContextMenuStrip?.Dispose(); _icon.Dispose(); _brand.Dispose(); }
        base.Dispose(disposing);
    }
}
