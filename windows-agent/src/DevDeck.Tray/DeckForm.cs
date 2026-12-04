using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;

// Shared application chrome only. This class never changes permissions, values or enabled states.
internal class DeckForm : Form {
    private readonly Icon _windowIcon=DeckTheme.LoadIcon();
    internal DeckForm() {
        SuspendLayout();
        AutoScaleMode = AutoScaleMode.Dpi;
        AutoScaleDimensions = new SizeF(96, 96);
        Font = DeckTheme.BodyFont;
        BackColor = SystemInformation.HighContrast ? SystemColors.Window : DeckTheme.Background;
        ForeColor = SystemInformation.HighContrast ? SystemColors.WindowText : DeckTheme.Ink;
        MinimumSize = new Size(500, 360);
        StartPosition = FormStartPosition.CenterScreen;
        DoubleBuffered = true;
        Icon=_windowIcon;
        ControlAdded += (_, e) => DeckTheme.Apply(e.Control);
        UiLanguage.Changed+=TranslateWindow;
    }

    private void TranslateWindow() { UiLanguage.Bind(this);DeckTheme.Reflow(this); }
    protected override void Dispose(bool disposing) { if(disposing)UiLanguage.Changed-=TranslateWindow;base.Dispose(disposing);if(disposing)_windowIcon.Dispose(); }

    protected override void OnLoad(EventArgs e) {
        ResumeLayout(true);
        PerformAutoScale();
        base.OnLoad(e);
        TranslateWindow();
    }

    protected override void OnShown(EventArgs e) {
        var area = Screen.FromControl(this).WorkingArea;
        Size = new Size(Math.Min(Width, area.Width - 32), Math.Min(Height, area.Height - 32));
        Location=new Point(Math.Clamp(Left,area.Left,Math.Max(area.Left,area.Right-Width)),Math.Clamp(Top,area.Top,Math.Max(area.Top,area.Bottom-Height)));
        DeckTheme.Reflow(this);
        base.OnShown(e);
    }

    protected override void OnHandleCreated(EventArgs e) {
        base.OnHandleCreated(e);
        if (!SystemInformation.HighContrast && OperatingSystem.IsWindowsVersionAtLeast(10, 0, 22000)) {
            int enabled = 1;
            _ = DwmSetWindowAttribute(Handle, 20, ref enabled, sizeof(int));
        }
    }

    [DllImport("dwmapi.dll")]
    private static extern int DwmSetWindowAttribute(IntPtr window, int attribute, ref int value, int size);
}

internal static class DeckTheme {
    internal static Icon LoadIcon() {
        using var input=typeof(DeckForm).Assembly.GetManifestResourceStream("DevDeck.Brand.ico")??throw new InvalidDataException("DEVDECK icon resource missing");
        using var icon=new Icon(input);return (Icon)icon.Clone();
    }
    internal static readonly Color Background = Color.FromArgb(13, 19, 30);
    internal static readonly Color Surface = Color.FromArgb(23, 33, 48);
    internal static readonly Color Border = Color.FromArgb(48, 65, 87);
    internal static readonly Color Ink = Color.FromArgb(234, 240, 250);
    internal static readonly Color Muted = Color.FromArgb(166, 182, 204);
    internal static readonly Color Accent = Color.FromArgb(148, 184, 255);
    internal static readonly Font BodyFont = new("Segoe UI", 10f);
    private static readonly Font HeadingFont = new("Segoe UI", 20f, FontStyle.Bold);
    private static readonly Font SectionFont = new("Segoe UI", 12f, FontStyle.Bold);
    private static readonly Font CodeFont = new("Consolas", 9.5f);
    private static readonly ConditionalWeakTable<Control, object> Styled = new();

    internal static void Apply(Control? control) {
        if (control is null || Styled.TryGetValue(control, out _)) return;
        Styled.Add(control, new object());
        // Respect the user's OS contrast palette instead of forcing custom colors.
        if (!SystemInformation.HighContrast) {
            control.ForeColor = Ink;
            control.BackColor = Background;
            control.Font = BodyFont;
            switch (control) {
                case Button button:
                    button.FlatStyle = FlatStyle.Flat;
                    button.FlatAppearance.BorderColor = Border;
                    button.FlatAppearance.MouseOverBackColor = Color.FromArgb(36, 51, 72);
                    button.FlatAppearance.MouseDownBackColor = Color.FromArgb(44, 62, 87);
                    button.BackColor = Surface;
                    button.MinimumSize = new Size(0, 44);
                    button.Padding = new Padding(12, 7, 12, 7);
                    button.UseVisualStyleBackColor = false;
                    if (button.Tag as string == "primary") {
                        button.BackColor = Accent;
                        button.ForeColor = Background;
                        button.FlatAppearance.BorderColor = Accent;
                        button.FlatAppearance.MouseOverBackColor = Color.FromArgb(177, 203, 255);
                        button.FlatAppearance.MouseDownBackColor = Color.FromArgb(122, 161, 237);
                    }
                    void Availability() {
                        button.BackColor=!button.Enabled?Background:button.Tag as string=="primary"?Accent:Surface;
                        button.ForeColor=button.Enabled&&button.Tag as string=="primary"?Background:Ink;
                    }
                    button.EnabledChanged+=(_,_)=>Availability();Availability();
                    button.Paint+=(_,e)=>{
                        if(button.Enabled||SystemInformation.HighContrast)return;
                        e.Graphics.Clear(Background);
                        using var outline=new Pen(Border);
                        e.Graphics.DrawRectangle(outline,0,0,Math.Max(0,button.Width-1),Math.Max(0,button.Height-1));
                        TextRenderer.DrawText(e.Graphics,button.Text,button.Font,Rectangle.Inflate(button.ClientRectangle,-10,-6),Muted,TextFormatFlags.HorizontalCenter|TextFormatFlags.VerticalCenter|TextFormatFlags.WordBreak|TextFormatFlags.NoPrefix);
                    };
                    break;
                case TextBoxBase text:
                    text.BorderStyle = BorderStyle.FixedSingle;
                    text.BackColor = Surface;
                    if (text.ReadOnly && text.Multiline) text.Font = CodeFont;
                    break;
                case ComboBox combo:
                    combo.FlatStyle = FlatStyle.Flat;
                    combo.BackColor = Surface;
                    break;
                case ListBox list:
                    list.BorderStyle = BorderStyle.FixedSingle;
                    list.BackColor = Surface;
                    break;
                case Label label:
                    label.UseMnemonic=false;
                    label.ForeColor = Muted;
                    if (label.Tag as string == "heading") { label.Font = HeadingFont; label.ForeColor = Ink; }
                    else if (label.Tag as string == "section") { label.Font = SectionFont; label.ForeColor = Ink; }
                    else if (label.Tag as string == "accent") label.ForeColor = Accent;
                    break;
                case PictureBox picture:
                    // Black-on-white QR quiet zone must remain scan-friendly in a dark window.
                    picture.BackColor = Color.White;
                    picture.Padding = new Padding(10);
                    picture.BorderStyle = BorderStyle.FixedSingle;
                    break;
            }
        }
        control.Margin = new Padding(4, 5, 4, 5);
        if (control is FlowLayoutPanel { FlowDirection: FlowDirection.TopDown } flow) {
            flow.WrapContents = false;
            // Autosized headers/footers must grow; scrolling them clips their preferred height.
            flow.AutoScroll = !flow.AutoSize;
            flow.ClientSizeChanged += (_, _) => Fit(flow);
            flow.ControlAdded += (_, _) => Fit(flow);
        }
        control.ControlAdded += (_, e) => Apply(e.Control);
        foreach (Control child in control.Controls) Apply(child);
    }

    internal static void Reflow(Control control) {
        if (control is FlowLayoutPanel { FlowDirection: FlowDirection.TopDown } flow) Fit(flow);
        foreach (Control child in control.Controls) Reflow(child);
    }

    private static void Fit(FlowLayoutPanel panel) {
        int width = panel.ClientSize.Width - panel.Padding.Horizontal - SystemInformation.VerticalScrollBarWidth - 8;
        if (width < 80) return;
        foreach (Control child in panel.Controls) {
            int available = Math.Max(60, width - child.Margin.Horizontal);
            if (child is Button nav && panel.Tag as string == "navigation") {
                nav.AutoSize=false;
                if(nav.Width!=available)nav.Width=available;
                nav.Height=Math.Max(nav.Height,48);
            }
            if (child is Label { AutoSize: true } || child is Button { AutoSize: true } || child is CheckBox { AutoSize:true }) {
                var maximum = new Size(available, 0);
                if (child.MaximumSize != maximum) child.MaximumSize = maximum;
            } else if (child is FlowLayoutPanel actions && actions.Tag as string == "actions") {
                var maximum=new Size(available,0);
                if(actions.MaximumSize!=maximum)actions.MaximumSize=maximum;
            } else if (child is TextBoxBase or ComboBox or ListBox && child.Dock == DockStyle.None && child.Width != available) child.Width = available;
        }
    }
}
