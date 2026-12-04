using System.Diagnostics;
using System.Text.Json;

internal sealed class FirstRunWindow : DeckForm {
    private readonly string _data;
    private readonly Func<string,bool,string[],Task<bool>> _run;
    private readonly TextBox _report = new() { Multiline=true, ReadOnly=true, ScrollBars=ScrollBars.Vertical, Dock=DockStyle.Fill, MinimumSize=new Size(0,120) };
    internal FirstRunWindow(string data, Func<string,bool,string[],Task<bool>> run) {
        _data=data; _run=run; Text="DEVDECK Host · Setup and compatibility"; Width=780; Height=650;
        var layout=new TableLayoutPanel { Dock=DockStyle.Fill, ColumnCount=1, RowCount=3, Padding=new Padding(24) };
        layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,100));
        layout.RowStyles.Add(new RowStyle(SizeType.AutoSize)); layout.RowStyles.Add(new RowStyle(SizeType.Absolute,160)); layout.RowStyles.Add(new RowStyle(SizeType.Percent,100));
        Controls.Add(layout);
        var welcome=new FlowLayoutPanel { AutoSize=true, Dock=DockStyle.Fill, FlowDirection=FlowDirection.TopDown, WrapContents=false };
        welcome.Controls.Add(new Label { AutoSize=true, Tag="accent", Text="DEVDECK HOST  /  GET STARTED" });
        welcome.Controls.Add(new Label { AutoSize=true, Tag="heading", Text="Your desktop. Within reach." });
        welcome.Controls.Add(new Label { AutoSize=true, MaximumSize=new Size(680,0), Text="Check dependencies, initialize your private Host identity, then start its local services. Connect your phone over approved USB or private Wi-Fi. No cloud account required." });
        layout.Controls.Add(welcome,0,0);
        welcome.Controls.Add(UiLanguage.Picker());
        layout.Controls.Add(_report,0,1);
        var actions=new FlowLayoutPanel { AutoScroll=true, Dock=DockStyle.Fill };
        layout.Controls.Add(actions,0,2);
        void Group(string title) {
            if(actions.Controls.Count>0)actions.SetFlowBreak(actions.Controls[^1],true);
            var label=new Label { Text=title,Tag="section",AutoSize=true,Padding=new Padding(0,10,0,0) };
            actions.Controls.Add(label);actions.SetFlowBreak(label,true);
        }
        Group("01 / Prepare this computer");
        Add(actions,"1. Check dependencies",Check);
        Add(actions,"2. Initialize Host",async () => { if(await _run("setup",false,["-Production"])) _report.Text="Identity initialized or preserved. Private data: "+_data+"\r\nStart Host next."; });
        Add(actions,"3. Start Host",async () => { if(await _run("start",false,[])) await Capabilities(); });
        Add(actions,"Detect capabilities",Capabilities);
        Group("02 / Connect and pair");
        Add(actions,"USB tools location",() => { using var dialog=new OpenFileDialog { Filter="Android Platform Tools|adb.exe", Title=UiLanguage.T("Select official adb.exe (Host must be stopped)") }; if(dialog.ShowDialog(this)==DialogResult.OK) { HostConfiguration.ConfigureAdb(_data,dialog.FileName); _report.Text="ADB location saved. Register a physical phone explicitly; no device was selected."; } return Task.CompletedTask; });
        Add(actions,"Register USB phone",() => Show(new UsbRegistrationWindow(_data)));
        Add(actions,"Wi-Fi / USB-only",() => Show(new LanConfigurationWindow(_data)));
        Add(actions,"Pair Controller",() => Show(new PairingWindow(_data)));
        Group("03 / Make it yours");
        Add(actions,"Approved applications",() => Show(new ApplicationsWindow(_data)));
        Add(actions,"Enable logon startup…",async () => { if(UiDialogs.Show(this,"Install a current-user interactive logon task?", "Optional startup",MessageBoxButtons.YesNo)==DialogResult.Yes) await _run("autostart",true,["-Action","Install"]); });
        Add(actions,"Finish setup",async () => { using var owner=new OwnerClient(_data); var registry=await owner.Call("setup/capabilities"); if(registry.GetProperty("capabilities").EnumerateArray().Any(capability=>capability.GetProperty("id").GetString()=="agent.connection")) throw new InvalidOperationException("Agent is unavailable"); HostConfiguration.Complete(_data); Close(); });
        Shown+=async (_,_)=>{ try { await Check(); } catch(Exception) { _report.Text="Dependency detection unavailable. Review the installation guide and retry."; } };
    }
    private static void Add(FlowLayoutPanel panel,string text,Func<Task> action) { var button=new Button { Text=text,AutoSize=true,Tag=text=="3. Start Host"?"primary":null }; panel.Controls.Add(button); button.Click+=async (_,_)=>{ panel.Enabled=false;button.Text="Working…"; try { await action(); } catch(Exception) { UiDialogs.Show("Operation unavailable or not confirmed. Check Host readiness and logs; no success was assumed.","DEVDECK"); } finally { if(!button.IsDisposed){button.Text=text;panel.Enabled=true;} } }; }
    private Task Show(Form window) { using(window) window.ShowDialog(this); return Task.CompletedTask; }
    private async Task Check() { var checks=await HostPrerequisites.Detect(); _report.Text=string.Join("\r\n\r\n",checks.Select(c=>$"{c.Id}: {(c.Ready?"READY":"ACTION REQUIRED")}\r\n{c.Explanation}\r\n{c.OfficialUrl}"))+"\r\n\r\nUse official downloads; setup never installs third-party runtimes automatically. Configure the dashboard on the paired Controller. No personal macro is enabled by default."; _report.Select(0,0); }
    private async Task Capabilities() { using var owner=new OwnerClient(_data); await owner.Call("setup/capabilities/probe",HttpMethod.Post); _report.Text="Read-only detection requested; refresh to see later results.\r\n"+JsonSerializer.Serialize(await owner.Call("setup/capabilities"),new JsonSerializerOptions { WriteIndented=true }); }
}

internal sealed class ApplicationsWindow : DeckForm {
    private readonly OwnerClient _owner;
    private string _revision="";
    private readonly ListBox _list=new() { Dock=DockStyle.Top,Height=180,DisplayMember="Label" };
    private readonly TextBox _id=new() { Width=150 }, _name=new() { Width=180 }, _path=new() { Width=600 }, _args=new() { Width=600,Text="[]" };
    private readonly CheckBox _enabled=new() { Text="Allow authorized Controllers to launch this app",Checked=true,AutoSize=true };
    private readonly Label _status=new() { AutoSize=true,MaximumSize=new Size(620,0),Text="Loading approved applications…" };
    private Action? _validate;
    private bool _saving;
    private sealed record Item(string Id,string Name,string? Executable,string Label,string Arguments,bool Enabled);
    internal ApplicationsWindow(string data) {
        _owner=new OwnerClient(data); Text="DEVDECK · Approved applications"; Width=1040; Height=820;MinimumSize=new Size(780,560);
        var frame=new TableLayoutPanel { Dock=DockStyle.Fill,ColumnCount=1,RowCount=2,Padding=new Padding(24) };
        frame.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,100));frame.RowStyles.Add(new RowStyle(SizeType.AutoSize));frame.RowStyles.Add(new RowStyle(SizeType.Percent,100));Controls.Add(frame);
        var header=new FlowLayoutPanel { AutoSize=true,Dock=DockStyle.Fill,FlowDirection=FlowDirection.TopDown,WrapContents=false };
        DeckUi.Header(header,"APPLICATION ALLOWLIST","Your apps. Your approval.","Only definitions approved on this Windows computer can be launched remotely. Discovery suggests installed apps; it never approves them.");frame.Controls.Add(header,0,0);
        var columns=new TableLayoutPanel { Dock=DockStyle.Fill,ColumnCount=2,RowCount=1 };columns.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,35));columns.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,65));frame.Controls.Add(columns,0,1);
        var catalog=new FlowLayoutPanel { Dock=DockStyle.Fill,FlowDirection=FlowDirection.TopDown,WrapContents=false,AutoScroll=true,Padding=new Padding(0,8,12,8) };
        var panel=new FlowLayoutPanel { Dock=DockStyle.Fill, FlowDirection=FlowDirection.TopDown,WrapContents=false,AutoScroll=true,Padding=new Padding(12,8,0,8) };
        columns.Controls.Add(catalog,0,0);columns.Controls.Add(panel,1,0);
        _list.Dock=DockStyle.None;_list.Height=300;DeckUi.Field(catalog,"Application library",_list,"Select an approved app or discover suggestions below. URL definitions remain managed separately.");
        DeckUi.Field(panel,"Stable application ID",_id,"Use a short stable ID. Controllers receive this ID, never the executable path.");DeckUi.Field(panel,"Display name",_name);
        DeckUi.Field(panel,"Executable on this computer",_path);
        var browse=new Button { Text="Browse local executable…",AutoSize=true }; panel.Controls.Add(browse); browse.Click+=(_,_)=>{ using var dialog=new OpenFileDialog { Filter="Executable|*.exe" }; if(dialog.ShowDialog(this)==DialogResult.OK) _path.Text=dialog.FileName; };
        DeckUi.Field(panel,"Predefined arguments",_args,"JSON string array, for example []. No shell commands. Only the Windows owner can approve arguments.");panel.Controls.Add(_enabled);
        var discover=new Button { Text="Discover known apps",AutoSize=true }; catalog.Controls.Add(discover); discover.Click+=async (_,_)=>{discover.Enabled=false;try{await Discover();}finally{if(!IsDisposed)discover.Enabled=true;}};
        var refresh=new Button { Text="Reload approved apps",AutoSize=true };catalog.Controls.Add(refresh);refresh.Click+=async (_,_)=>await LoadApproved();
        var approve=new Button { Text="Approve this definition",AutoSize=true,Tag="primary",Enabled=false }; panel.Controls.Add(approve);panel.Controls.Add(_status);DeckUi.CloseButton(this,panel);
        _validate=()=>{bool valid=false;try{valid=!_saving&&_revision.Length>0&&!string.IsNullOrWhiteSpace(_id.Text)&&!string.IsNullOrWhiteSpace(_name.Text)&&WindowsPathValid(_path.Text)&&_args.Text.Length<=8192&&JsonSerializer.Deserialize<string[]>(_args.Text)!=null;}catch(Exception){}approve.Enabled=valid;};
        foreach(var input in new[]{_id,_name,_path,_args})input.TextChanged+=(_,_)=>_validate();
        approve.Click+=async (_,_)=>{ _saving=true;approve.Enabled=false;try { if(!WindowsPathValid(_path.Text)) throw new InvalidDataException(); var args=JsonSerializer.Deserialize<string[]>(_args.Text)??throw new InvalidDataException(); if(UiDialogs.Show(this,"Allow this fixed executable and arguments to be launched by authorized Controllers?","Local approval",MessageBoxButtons.YesNo,MessageBoxIcon.Question,MessageBoxDefaultButton.Button2)!=DialogResult.Yes) return; _status.Text="Saving through the authenticated owner API…";await _owner.Call("applications",HttpMethod.Put,new { revision=_revision,application=new { id=_id.Text,name=_name.Text,icon="app",executable=_path.Text,url=(string?)null,arguments=args,enabled=_enabled.Checked } }); await LoadApproved(); } catch(Exception) { _status.Text="Definition not confirmed. Choose a valid local executable, check the fields and JSON arguments, then reload if the registry changed."; }finally{_saving=false;if(!IsDisposed)_validate();} };
        _list.SelectedIndexChanged+=(_,_)=>{ if(_list.SelectedItem is Item item) { _id.Text=item.Id; _name.Text=item.Name; _path.Text=item.Executable??""; _args.Text=item.Arguments; _enabled.Checked=item.Enabled; } };
        Shown+=async (_,_)=>await LoadApproved(); FormClosed+=(_,_)=>_owner.Dispose();
    }
    private static bool WindowsPathValid(string path)=>Path.IsPathFullyQualified(path)&&!path.StartsWith(@"\\")&&Path.GetExtension(path).Equals(".exe",StringComparison.OrdinalIgnoreCase)&&File.Exists(path);
    private async Task LoadApproved() { try { _revision="";_validate?.Invoke();_status.Text="Reading the current allowlist…";var data=await _owner.Call("applications");if(IsDisposed)return; _revision=data.GetProperty("revision").GetString()!; _list.Items.Clear(); foreach(var app in data.GetProperty("applications").EnumerateArray()) { if(app.GetProperty("executable").ValueKind!=JsonValueKind.String) continue; string id=app.GetProperty("id").GetString()!,name=app.GetProperty("name").GetString()!; _list.Items.Add(new Item(id,name,app.GetProperty("executable").GetString(),name+" · approved",app.GetProperty("arguments").GetRawText(),app.GetProperty("enabled").GetBoolean())); } _validate?.Invoke();_status.Text=_list.Items.Count==0?"No approved executable apps. Discover suggestions or browse to an app you trust.":$"{_list.Items.Count} approved executable app(s). Select one to review its definition."; } catch(Exception) { if(!IsDisposed)_status.Text="Owner registry unavailable. Start Host, then reload. Your edits have not been approved."; } }
    private async Task Discover() { try { await LoadApproved();var data=await _owner.Call("applications/discover");if(IsDisposed)return; foreach(var app in data.EnumerateArray()) { string name=app.GetProperty("name").GetString()!; _list.Items.Add(new Item(app.GetProperty("id").GetString()!,name,app.GetProperty("executable").GetString(),name+" · "+app.GetProperty("status").GetString(),"[]",false)); }_status.Text="Discovery complete. Suggestions remain disabled until you explicitly approve a definition."; } catch(Exception) { if(!IsDisposed)_status.Text="Discovery unavailable. Nothing was approved. You can browse to a trusted local executable instead."; } }
}
