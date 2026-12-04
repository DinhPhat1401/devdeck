internal sealed class HostWindow : DeckForm {
    private readonly string _data;
    private readonly Func<string,Task> _action;
    private readonly Label _state=new() { AutoSize=true,Tag="heading",Text="Checking Host…" };
    private readonly Label _backend=new() { AutoSize=true,Text="Backend · Not checked" };
    private readonly Label _agent=new() { AutoSize=true,Text="Windows Agent · Not checked" };
    private readonly Label _usb=new() { AutoSize=true,Text="USB · Not checked" };
    private readonly Label _lan=new() { AutoSize=true,Text="Private Wi-Fi · Not checked" };
    private readonly Label _devices=new() { AutoSize=true,Text="Trusted devices · Not checked" };
    private readonly Label _updated=new() { AutoSize=true,Text="Status is read from this installation only." };
    private readonly System.Windows.Forms.Timer _timer=new() { Interval=10000 };
    private readonly List<Button> _actions=[];
    private bool _refreshing,_busy;

    internal HostWindow(string data,Func<string,Task> action) {
        _data=data;_action=action;Text="DEVDECK Host";Width=1080;Height=780;MinimumSize=new Size(720,560);
        var navigation=new FlowLayoutPanel { Tag="navigation",Dock=DockStyle.Left,Width=206,FlowDirection=FlowDirection.TopDown,WrapContents=false,AutoScroll=true,Padding=new Padding(16,24,12,16) };
        var content=new FlowLayoutPanel { Dock=DockStyle.Fill,FlowDirection=FlowDirection.TopDown,WrapContents=false,AutoScroll=true,Padding=new Padding(28,24,24,24) };
        Controls.Add(content);Controls.Add(navigation);
        DeckUi.Header(navigation,"DEVDECK","Host","Local. Private. Yours.");
        navigation.Controls.Add(new Label { Text="Language / Ngôn ngữ",AutoSize=true });navigation.Controls.Add(UiLanguage.Picker());
        Nav(navigation,"Setup","setup");
        Nav(navigation,"Pair Android","pair",true);
        Nav(navigation,"Trusted devices","devices");
        Nav(navigation,"USB connection","usb");
        Nav(navigation,"Private Wi-Fi","lan");
        Nav(navigation,"Approved apps","apps");
        Nav(navigation,"Open dashboard","dashboard");
        Nav(navigation,"Open logs","logs");
        DeckUi.Header(content,"HOST OVERVIEW","Your Windows control center.","Manage this Windows Host and approve your Controller here. Hardware controls and dashboard customization live on your paired Controller.");
        content.Controls.Add(_state);
        DeckUi.Section(content,"Service readiness","Process state and authenticated service reachability are separate checks.");
        content.Controls.Add(_backend);content.Controls.Add(_agent);
        DeckUi.Section(content,"Connections & trust","USB is available only after explicit phone registration. Wi-Fi requires an approved private adapter and TLS.");
        content.Controls.Add(_usb);content.Controls.Add(_lan);content.Controls.Add(_devices);
        var controls=DeckUi.Actions(content);
        Nav(controls,"Start Host","start",true);Nav(controls,"Restart","restart");Nav(controls,"Stop","stop");
        var refresh=new Button { Text="Refresh status",AutoSize=true };controls.Controls.Add(refresh);refresh.Click+=async (_,_)=>await RefreshStatus();
        content.Controls.Add(_updated);
        DeckUi.Status(content,"Closing this window leaves the Host in the notification area. Use Stop to shut down services; Exit DEVDECK in the Tray also stops the owned stack.");
        Shown+=async (_,_)=>{await RefreshStatus();if(!IsDisposed)_timer.Start();};
        Activated+=async (_,_)=>{_timer.Start();await RefreshStatus();};
        Deactivate+=(_,_)=>_timer.Stop();
        _timer.Tick+=async (_,_)=>await RefreshStatus();
        FormClosed+=(_,_)=>{_timer.Stop();_timer.Dispose();};
    }
    private void Nav(Control parent,string title,string command,bool primary=false) {
        var button=new Button { Text=title,AutoSize=true,Tag=primary?"primary":null };
        parent.Controls.Add(button);_actions.Add(button);
        button.Click+=async (_,_)=>{
            if(_busy)return;_busy=true;foreach(var item in _actions)item.Enabled=false;
            try { await _action(command);await RefreshStatus(); }
            catch(Exception) { if(!IsDisposed)_updated.Text="Operation not confirmed. Review setup and logs before retrying."; }
            finally { _busy=false;if(!IsDisposed)foreach(var item in _actions)item.Enabled=true; }
        };
    }
    private async Task RefreshStatus() {
        if(_refreshing||IsDisposed||WindowState==FormWindowState.Minimized)return;_refreshing=true;
        try {
            _state.Text=RuntimeState.Read(_data);
            async Task<(string backend,string devices,string lan)> Backend() {
                try { using var owner=new OwnerClient(_data);var devices=await owner.Call("devices");var lan=await owner.Call("lan");var status=lan.GetProperty("status");
                    return ("Backend · Authenticated owner API reachable",$"Trusted client records · {devices.GetArrayLength()}","Private Wi-Fi · "+status.GetProperty("reason").GetString());
                } catch(Exception) { return ("Backend · Unavailable or setup incomplete","Trusted devices · Unavailable","Private Wi-Fi · Not verified"); }
            }
            async Task<(string agent,string usb)> Agent() {
                try { using var agent=new AgentOwnerClient(_data);var health=await agent.Call("health");var usb=await agent.Call("adb/status");
                    return (health.GetProperty("status").GetString()=="UP"?"Windows Agent · Healthy":"Windows Agent · Not ready","USB · "+usb.GetProperty("state").GetString()+" — "+usb.GetProperty("reason").GetString());
                } catch(Exception) { return ("Windows Agent · Unavailable or setup incomplete","USB · Not verified"); }
            }
            var backend=Backend();var agent=Agent();await Task.WhenAll(backend,agent);
            if(IsDisposed)return;
            var b=await backend;var a=await agent;
            _backend.Text=b.backend;_devices.Text=b.devices;_lan.Text=b.lan;_agent.Text=a.agent;_usb.Text=a.usb;
            _updated.Text=$"Last checked {DateTime.Now:T} · Refreshes every 10 seconds while this window is active. No hardware probe is requested.";
        } finally {_refreshing=false;}
    }
}
