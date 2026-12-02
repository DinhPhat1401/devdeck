using System.Diagnostics;
using System.Text.Json;

internal static class Program
{
    [STAThread]
    private static void Main()
    {
        using var mutex = new Mutex(true, "Local\\DEVDECK.Tray." + Environment.UserName, out bool owner);
        if (!owner || !Environment.UserInteractive) return;
        ApplicationConfiguration.Initialize();
        using var tray = new HostTray();
        Application.Run(tray);
    }
}

internal sealed class HostTray : ApplicationContext
{
    private readonly string _root = Path.GetFullPath(Path.Combine(AppContext.BaseDirectory, ".."));
    private readonly string _data = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "DEVDECK", "production");
    private readonly NotifyIcon _icon;
    private readonly ToolStripMenuItem _state = new("Stopped") { Enabled = false };
    private readonly System.Windows.Forms.Timer _timer = new() { Interval = 5000 };
    private readonly Icon _brand = CreateIcon();
    private bool _busy;

    internal HostTray()
    {
        var menu = new ContextMenuStrip();
        menu.Items.Add(_state);
        Add(menu, "Start DEVDECK", () => Run("start", false));
        Add(menu, "Stop DEVDECK", () => Run("stop", false));
        Add(menu, "Restart DEVDECK", () => Run("restart", false));
        Add(menu, "Open Dashboard", () => OpenPage("/"));
        Add(menu, "Pair Android Device", () => Run("status", true, "-PairDevice"));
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
    }

    private static void Add(ToolStripDropDown menu, string label, Func<Task> action) =>
        menu.Items.Add(label, null, async (_, _) => await action());

    private void Refresh()
    {
        try
        {
            using var state = JsonDocument.Parse(File.ReadAllText(Path.Combine(_data, "runtime.json")));
            var data = state.RootElement;
            string runtime = data.GetProperty("state").GetString()!;
            string? transport = data.TryGetProperty("authenticatedTransport", out var route) ? route.GetString() : null;
            string? mode = data.TryGetProperty("resourceMode", out var resource) ? resource.GetString() : null;
            _state.Text = runtime switch
            {
                "running" when transport == "USB" => "Connected through USB",
                "running" when transport == "WIFI" => "Connected through Wi-Fi",
                "running" when mode == "STANDBY" => "Standby",
                "running" => "Running",
                "starting" => "Starting",
                "stopping" => "Stopping",
                "degraded" => "Degraded",
                "reconnecting" => "Reconnecting",
                _ => "Error"
            };
        }
        catch (FileNotFoundException) { _state.Text = "Stopped"; }
        catch (DirectoryNotFoundException) { _state.Text = "Stopped"; }
        catch (Exception) { _state.Text = "Status unavailable"; }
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
        catch (Exception) { MessageBox.Show("DEVDECK could not run the operation.", "DEVDECK"); return false; }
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
