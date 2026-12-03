using System.Diagnostics;
using System.Text.Json;

internal sealed class FirstRunWindow : Form {
    private readonly string _data;
    private readonly Func<string,bool,string[],Task<bool>> _run;
    private readonly TextBox _report = new() { Multiline=true, ReadOnly=true, ScrollBars=ScrollBars.Vertical, Dock=DockStyle.Fill };
    internal FirstRunWindow(string data, Func<string,bool,string[],Task<bool>> run) {
        _data=data; _run=run; Text="DEVDECK Host · Setup and compatibility"; Width=780; Height=650;
        var layout=new TableLayoutPanel { Dock=DockStyle.Fill, RowCount=3, Padding=new Padding(16) };
        layout.RowStyles.Add(new RowStyle(SizeType.AutoSize)); layout.RowStyles.Add(new RowStyle(SizeType.Percent,100)); layout.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        Controls.Add(layout);
        layout.Controls.Add(new Label { AutoSize=true, MaximumSize=new Size(720,0), Text="DEVDECK Host connects your own Windows computer to DEVDECK Controller. No cloud account is required. Start with dependency checks, initialize this user's identity, then start the Host. USB and LAN remain explicit choices. Unsupported hardware is normal." });
        layout.Controls.Add(_report);
        var actions=new FlowLayoutPanel { AutoSize=true, Dock=DockStyle.Fill };
        layout.Controls.Add(actions);
        Add(actions,"1. Check dependencies",Check);
        Add(actions,"2. Initialize Host",async () => { if(await _run("setup",false,["-Production"])) _report.Text="Identity initialized or preserved. Private data: "+_data+"\r\nStart Host next."; });
        Add(actions,"3. Start Host",async () => { if(await _run("start",false,[])) await Capabilities(); });
        Add(actions,"Detect capabilities",Capabilities);
        Add(actions,"USB tools location",() => { using var dialog=new OpenFileDialog { Filter="Android Platform Tools|adb.exe", Title="Select official adb.exe (Host must be stopped)" }; if(dialog.ShowDialog(this)==DialogResult.OK) { HostConfiguration.ConfigureAdb(_data,dialog.FileName); _report.Text="ADB location saved. Register a physical phone explicitly; no device was selected."; } return Task.CompletedTask; });
        Add(actions,"Register USB phone",() => Show(new UsbRegistrationWindow(_data)));
        Add(actions,"Wi-Fi / USB-only",() => Show(new LanConfigurationWindow(_data)));
        Add(actions,"Pair Controller",() => Show(new PairingWindow(_data)));
        Add(actions,"Approved applications",() => Show(new ApplicationsWindow(_data)));
        Add(actions,"Enable logon startup…",async () => { if(MessageBox.Show(this,"Install a current-user interactive logon task?", "Optional startup",MessageBoxButtons.YesNo)==DialogResult.Yes) await _run("autostart",true,["-Action","Install"]); });
        Add(actions,"Finish setup",async () => { using var owner=new OwnerClient(_data); var registry=await owner.Call("setup/capabilities"); if(registry.GetProperty("capabilities").EnumerateArray().Any(capability=>capability.GetProperty("id").GetString()=="agent.connection")) throw new InvalidOperationException("Agent is unavailable"); HostConfiguration.Complete(_data); Close(); });
        Shown+=async (_,_)=>{ try { await Check(); } catch(Exception) { _report.Text="Dependency detection unavailable. Review the installation guide and retry."; } };
    }
    private static void Add(FlowLayoutPanel panel,string text,Func<Task> action) { var button=new Button { Text=text,AutoSize=true }; panel.Controls.Add(button); button.Click+=async (_,_)=>{ button.Enabled=false; try { await action(); } catch(Exception) { MessageBox.Show("Operation unavailable or not confirmed. Check Host readiness and logs; no success was assumed.","DEVDECK"); } finally { if(!button.IsDisposed) button.Enabled=true; } }; }
    private Task Show(Form window) { using(window) window.ShowDialog(this); return Task.CompletedTask; }
    private async Task Check() { var checks=await HostPrerequisites.Detect(); _report.Text=string.Join("\r\n\r\n",checks.Select(c=>$"{c.Id}: {(c.Ready?"READY":"ACTION REQUIRED")}\r\n{c.Explanation}\r\n{c.OfficialUrl}"))+"\r\n\r\nUse official downloads; setup never installs third-party runtimes automatically. Configure the dashboard on the paired Controller. No personal macro is enabled by default."; }
    private async Task Capabilities() { using var owner=new OwnerClient(_data); await owner.Call("setup/capabilities/probe",HttpMethod.Post); _report.Text="Read-only detection requested; refresh to see later results.\r\n"+JsonSerializer.Serialize(await owner.Call("setup/capabilities"),new JsonSerializerOptions { WriteIndented=true }); }
}

internal sealed class ApplicationsWindow : Form {
    private readonly OwnerClient _owner;
    private string _revision="";
    private readonly ListBox _list=new() { Dock=DockStyle.Top,Height=180,DisplayMember="Label" };
    private readonly TextBox _id=new() { Width=150 }, _name=new() { Width=180 }, _path=new() { Width=600 }, _args=new() { Width=600,Text="[]" };
    private readonly CheckBox _enabled=new() { Text="Enabled",Checked=true,AutoSize=true };
    private sealed record Item(string Id,string Name,string? Executable,string Label,string Arguments,bool Enabled);
    internal ApplicationsWindow(string data) {
        _owner=new OwnerClient(data); Text="DEVDECK · Locally approved applications"; Width=740; Height=600;
        var panel=new FlowLayoutPanel { Dock=DockStyle.Fill, FlowDirection=FlowDirection.TopDown,WrapContents=false,AutoScroll=true,Padding=new Padding(16) }; Controls.Add(panel);
        panel.Controls.Add(new Label { AutoSize=true,MaximumSize=new Size(660,0),Text="Discovery is a suggestion, never approval. Select an entry or browse to an executable you trust. Android cannot register paths or arguments. Existing URL entries are managed separately and remain unchanged." });
        panel.Controls.Add(_list); panel.Controls.Add(new Label { AutoSize=true,Text="Stable ID / display name" }); panel.Controls.Add(_id); panel.Controls.Add(_name);
        panel.Controls.Add(new Label { AutoSize=true,Text="Approved executable" }); panel.Controls.Add(_path);
        panel.Controls.Add(new Label { AutoSize=true,Text="Predefined arguments (JSON string array)" }); panel.Controls.Add(_args); panel.Controls.Add(_enabled);
        var browse=new Button { Text="Browse local executable…",AutoSize=true }; panel.Controls.Add(browse); browse.Click+=(_,_)=>{ using var dialog=new OpenFileDialog { Filter="Executable|*.exe" }; if(dialog.ShowDialog(this)==DialogResult.OK) _path.Text=dialog.FileName; };
        var discover=new Button { Text="Discover known apps",AutoSize=true }; panel.Controls.Add(discover); discover.Click+=async (_,_)=>await Discover();
        var approve=new Button { Text="Approve this definition",AutoSize=true }; panel.Controls.Add(approve);
        approve.Click+=async (_,_)=>{ try { if(!WindowsPathValid(_path.Text)) throw new InvalidDataException(); var args=JsonSerializer.Deserialize<string[]>(_args.Text)??throw new InvalidDataException(); if(MessageBox.Show(this,"Allow this fixed executable and arguments to be launched by authorized Controllers?","Local approval",MessageBoxButtons.YesNo)!=DialogResult.Yes) return; await _owner.Call("applications",HttpMethod.Put,new { revision=_revision,application=new { id=_id.Text,name=_name.Text,icon="app",executable=_path.Text,url=(string?)null,arguments=args,enabled=_enabled.Checked } }); await LoadApproved(); } catch(Exception) { MessageBox.Show("Definition not saved. Check executable, bounded JSON arguments and reload after a revision conflict."); } };
        _list.SelectedIndexChanged+=(_,_)=>{ if(_list.SelectedItem is Item item) { _id.Text=item.Id; _name.Text=item.Name; _path.Text=item.Executable??""; _args.Text=item.Arguments; _enabled.Checked=item.Enabled; } };
        Shown+=async (_,_)=>await LoadApproved(); FormClosed+=(_,_)=>_owner.Dispose();
    }
    private static bool WindowsPathValid(string path)=>Path.IsPathFullyQualified(path)&&!path.StartsWith(@"\\")&&Path.GetExtension(path).Equals(".exe",StringComparison.OrdinalIgnoreCase)&&File.Exists(path);
    private async Task LoadApproved() { try { var data=await _owner.Call("applications"); _revision=data.GetProperty("revision").GetString()!; _list.Items.Clear(); foreach(var app in data.GetProperty("applications").EnumerateArray()) { if(app.GetProperty("executable").ValueKind!=JsonValueKind.String) continue; string id=app.GetProperty("id").GetString()!,name=app.GetProperty("name").GetString()!; _list.Items.Add(new Item(id,name,app.GetProperty("executable").GetString(),name+" · approved",app.GetProperty("arguments").GetRawText(),app.GetProperty("enabled").GetBoolean())); } } catch(Exception) { MessageBox.Show("Owner registry unavailable. Start Host first."); } }
    private async Task Discover() { try { await LoadApproved(); foreach(var app in (await _owner.Call("applications/discover")).EnumerateArray()) { string name=app.GetProperty("name").GetString()!; _list.Items.Add(new Item(app.GetProperty("id").GetString()!,name,app.GetProperty("executable").GetString(),name+" · "+app.GetProperty("status").GetString(),"[]",false)); } } catch(Exception) { MessageBox.Show("Discovery unavailable. Nothing was approved."); } }
}
