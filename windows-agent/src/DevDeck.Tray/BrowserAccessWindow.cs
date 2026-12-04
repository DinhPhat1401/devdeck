internal sealed class BrowserAccessWindow : DeckForm {
    private readonly OwnerClient _owner;
    private readonly TextBox _token=new() { ReadOnly=true,UseSystemPasswordChar=true,Width=580,TabStop=false };
    private readonly System.Windows.Forms.Timer _timer=new() { Interval=1000 };
    private string? _issued;
    private DateTimeOffset _expires;
    internal BrowserAccessWindow(string data,Func<Task> openBrowser) {
        _owner=new OwnerClient(data);Text="DEVDECK · Local browser access";Width=740;Height=660;
        var page=DeckUi.Page(this,"OPTIONAL / LOCAL BROWSER","Open your desktop dashboard.","Android uses secure pairing. A browser on this Windows computer uses a separate short-lived session issued by the local owner. No permanent browser token is restored.");
        var create=new Button { Text="Create temporary browser access",AutoSize=true,Tag="primary" };page.Controls.Add(create);
        DeckUi.Field(page,"Temporary access token",_token,"Valid only on this computer's loopback dashboard. Never paste into another site or share it with a phone.");
        var actions=DeckUi.Actions(page);
        var copy=new Button { Text="Copy temporary token",AutoSize=true,Enabled=false };actions.Controls.Add(copy);
        var open=new Button { Text="Open local dashboard",AutoSize=true };actions.Controls.Add(open);
        var status=DeckUi.Status(page,"Create a session, open the dashboard, then paste the temporary token into Settings → Device access. Sessions expire automatically; create another only when needed.");
        DeckUi.Status(page,"Copying uses the Windows clipboard, which other local apps and clipboard history may access. This window never puts credentials in URLs, logs or files.");
        DeckUi.CloseButton(this,page);
        open.Click+=async (_,_)=>await openBrowser();
        create.Click+=async (_,_)=>{
            create.Enabled=copy.Enabled=false;status.Text="Requesting access through the authenticated local owner API…";
            try { var grant=await _owner.Call("browser-session",HttpMethod.Post);if(IsDisposed)return;
                _issued=grant.GetProperty("token").GetString()??throw new InvalidDataException();_expires=grant.GetProperty("expiresAt").GetDateTimeOffset();
                _token.Text=_issued;copy.Enabled=true;_timer.Start();status.Text=$"Session ready until {_expires.LocalDateTime:T}. Paste only into the local DEVDECK dashboard.";
            } catch(Exception) { if(!IsDisposed){status.Text="Access not confirmed. Start Host and retry explicitly; no request was retried automatically.";create.Enabled=true;} }
        };
        copy.Click+=(_,_)=>{if(_issued==null||DateTimeOffset.UtcNow>=_expires)return;try{Clipboard.SetText(_issued);status.Text="Copied. Paste only into the local dashboard's Device token field. Do not share this token.";}catch(System.Runtime.InteropServices.ExternalException){status.Text="Clipboard busy. Try Copy again; no new session is created.";}};
        _timer.Tick+=(_,_)=>{if(DateTimeOffset.UtcNow<_expires)return;_timer.Stop();copy.Enabled=false;create.Enabled=true;_token.Clear();_issued=null;status.Text="Session expired. Create a new one when needed; access was not renewed automatically.";};
        FormClosed+=(_,_)=>{_timer.Stop();_timer.Dispose();_token.Clear();_issued=null;_owner.Dispose();};
    }
}
