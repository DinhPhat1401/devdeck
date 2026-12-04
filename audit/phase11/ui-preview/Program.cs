using System.Reflection;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

// Local QA only: constructors use an isolated profile and no real Host is started.
internal static class Preview {
    [STAThread]
    private static void Main(string[] args) {
        ApplicationConfiguration.Initialize();
        if (args.Length != 2) throw new ArgumentException("Supply --verify or a form name, and an isolated profile directory.");
        if(args[0]=="--brand"){BrandAsset.Write(Path.GetFullPath(args[1]));return;}
        string root = Path.GetFullPath(args[1]);
        Directory.CreateDirectory(root);
        File.WriteAllText(Path.Combine(root,"production.json"),JsonSerializer.Serialize(new { httpPort=33300,agentPort=33365,usbPort=33344 }));
        var plain=RandomNumberGenerator.GetBytes(32);
        var encoded=Encoding.Unicode.GetBytes(Convert.ToHexString(plain));
        var secret=Convert.ToHexString(ProtectedData.Protect(encoded,null,DataProtectionScope.CurrentUser));
        CryptographicOperations.ZeroMemory(plain);CryptographicOperations.ZeroMemory(encoded);
        File.WriteAllText(Path.Combine(root,"secrets.dpapi.json"),JsonSerializer.Serialize(new { agent=secret, @operator=secret }));
        var assembly=Assembly.Load("DevDeck.Tray");
        assembly.GetType("UiLanguage",true)!.GetMethod("Configure",BindingFlags.Static|BindingFlags.NonPublic)!.Invoke(null,[Path.Combine(root,"ui-language.json")]);
        if(args[0]=="--verify-languages"){LocaleContracts.Verify(assembly,root);return;}
        string[] names=["HostWindow","BrowserAccessWindow","FirstRunWindow","ApplicationsWindow","UsbRegistrationWindow","LanConfigurationWindow","PairingWindow","TrustedDevicesWindow"];
        Form Create(string name) {
            var type=assembly.GetType(name,true)!;
            Task Navigate(string command) {
                var targets=new Dictionary<string,string>{{"setup","FirstRunWindow"},{"pair","PairingWindow"},{"devices","TrustedDevicesWindow"},{"usb","UsbRegistrationWindow"},{"lan","LanConfigurationWindow"},{"apps","ApplicationsWindow"},{"dashboard","BrowserAccessWindow"}};
                if(targets.TryGetValue(command,out var target)){using var child=Create(target);child.Text+=" · Isolated UI preview";child.ShowDialog();}
                return Task.CompletedTask;
            }
            object[] parameters=name=="HostWindow"?[root,(Func<string,Task>)Navigate]:name=="BrowserAccessWindow"?[root,(Func<Task>)(()=>Task.CompletedTask)]:name=="FirstRunWindow"?[root,(Func<string,bool,string[],Task<bool>>)((_,_,_)=>Task.FromResult(false))]:[root];
            return (Form)Activator.CreateInstance(type,BindingFlags.Instance|BindingFlags.Public|BindingFlags.NonPublic,null,parameters,null)!;
        }
        if(args[0]=="--verify") {
            var counts=new Dictionary<string,int>();
            foreach(string name in names) {
                using var form=Create(name);
                var controls=Descendants(form).ToArray();counts[name]=controls.Length;
                if(form.AutoScaleMode!=AutoScaleMode.Dpi)throw new Exception("DPI mode lost");
                if(!SystemInformation.HighContrast && controls.OfType<Button>().Any(b=>b.MinimumSize.Height<44))throw new Exception("Small action target");
                if(name=="PairingWindow" && controls.OfType<Button>().Single(b=>b.Text=="Approve matching phone").Enabled)throw new Exception("Unconfirmed pairing approval became enabled");
                if(name=="UsbRegistrationWindow" && controls.OfType<ComboBox>().Any(c=>c.SelectedIndex!=-1))throw new Exception("USB device was automatically selected");
                if(name=="BrowserAccessWindow" && controls.OfType<Button>().Single(b=>b.Text=="Copy temporary token").Enabled)throw new Exception("Browser token exposed before explicit owner action");
                if(name=="ApplicationsWindow" && controls.OfType<Button>().Single(b=>b.Text=="Approve this definition").Enabled)throw new Exception("Incomplete application can be approved");
                if(name=="LanConfigurationWindow" && controls.OfType<Button>().Single(b=>b.Text=="Enable selected private interface").Enabled)throw new Exception("LAN can be enabled before explicit adapter selection");
                if(name=="TrustedDevicesWindow" && controls.OfType<Button>().Where(b=>b.Text is "Apply profile" or "Revoke device").Any(b=>b.Enabled))throw new Exception("Device mutation enabled without selection");
                if(name=="PairingWindow" && !SystemInformation.HighContrast && controls.OfType<PictureBox>().Any(p=>p.BackColor!=Color.White))throw new Exception("QR background contrast changed");
            }
            File.WriteAllText(Path.Combine(root,"result.json"),JsonSerializer.Serialize(new {status="PASS",forms=counts,scope="Constructors/theme/DPI/disabled approval/explicit USB selection; no shown events or live pairing"}));
        } else {
            if(!names.Contains(args[0]))throw new ArgumentException("Unknown preview");
            if(System.Net.NetworkInformation.IPGlobalProperties.GetIPGlobalProperties().GetActiveTcpListeners().Any(endpoint=>endpoint.Port is 33300 or 33365 or 33344))throw new InvalidOperationException("QA ports are occupied; refusing to contact unrelated services.");
            using var form=Create(args[0]);
            form.Text+=" · Isolated UI preview";
            if(args[0]=="HostWindow")foreach(var button in Descendants(form).OfType<Button>().Where(b=>b.Text is "Start Host" or "Restart" or "Stop"))button.Enabled=false;
            form.Shown+=(_,_)=>{
                var timer=new System.Windows.Forms.Timer { Interval=500 };
                timer.Tick+=(_,_)=>{timer.Stop();timer.Dispose();File.WriteAllText(Path.Combine(root,"layout.json"),JsonSerializer.Serialize(new {form=form.Bounds,controls=Descendants(form).Select(c=>new {type=c.GetType().Name,text=c is Label?c.Text:null,bounds=c.Bounds,parent=c.Parent?.GetType().Name,auto=c.AutoSize,visible=c.Visible}).ToArray()}));};
                timer.Start();
            };
            // Preview never permits service startup or settings mutations through the setup callback.
            Application.Run(form);
        }
    }
    private static IEnumerable<Control> Descendants(Control parent) {
        foreach(Control child in parent.Controls){yield return child;foreach(var nested in Descendants(child))yield return nested;}
    }
}
