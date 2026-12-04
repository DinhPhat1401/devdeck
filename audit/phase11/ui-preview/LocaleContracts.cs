using System.Reflection;
using System.Text.Json;

internal static class LocaleContracts {
    internal static void Verify(Assembly assembly,string root) {
        var type=assembly.GetType("UiLanguage",true)!;
        object? Call(string name,params object[] args)=>type.GetMethod(name,BindingFlags.Static|BindingFlags.NonPublic,null,args.Select(a=>a.GetType()).ToArray(),null)!.Invoke(null,args);
        string T(string text)=>(string)Call("T",text)!;
        int assertions=0;
        void Require(bool condition,string message){assertions++;if(!condition)throw new InvalidOperationException(message);}
        string file=Path.Combine(root,"locale-preference.json");Call("Configure",file);
        using var panel=new Panel();using var title=new Label {Text="Settings"};using var status=new Label {Text="Waiting for phone · 42s remaining"};
        using var name=new TextBox {Text="Home",AccessibleName="Name"};using var token=new TextBox {Text="Settings",ReadOnly=true,UseSystemPasswordChar=true,AccessibleName="Temporary access token"};
        using var roles=new ComboBox();roles.Items.Add("MONITOR_ONLY");roles.SelectedIndex=0;
        using var approve=new Button {Text="Approve matching phone",Enabled=false};
        panel.Controls.AddRange([title,status,name,token,roles,approve]);
        type.GetMethod("Bind",BindingFlags.Static|BindingFlags.NonPublic,null,[typeof(Control)],null)!.Invoke(null,[panel]);
        Require((bool)Call("Change","vi")!,"Preference not saved");
        // Normal windows subscribe through DeckForm; this unshown control fixture binds explicitly.
        type.GetMethod("Bind",BindingFlags.Static|BindingFlags.NonPublic,null,[typeof(Control)],null)!.Invoke(null,[panel]);
        Require(title.Text=="Cài đặt","Vietnamese title missing");
        Require(status.Text=="Đang chờ điện thoại · còn 42s","Dynamic template incorrect");
        Require(name.Text=="Home"&&token.Text=="Settings"&&roles.SelectedItem?.ToString()=="MONITOR_ONLY"&&!approve.Enabled,"User data/permissions mutated");
        Require(name.AccessibleName=="Tên"&&token.AccessibleName=="Token truy cập tạm thời","Accessible input labels not localized");
        Require(T("NVIDIA RTX 4050")=="NVIDIA RTX 4050"&&T("CPU")=="CPU"&&T("MONITOR_ONLY")=="MONITOR_ONLY","Technical identifiers translated");
        Require(T("Session ready until 12:00. Paste only into the local DEVDECK dashboard.").Contains("12:00"),"Template value lost");
        Require(T("Phone CPU · PENDING · 42s\nRequested: MONITOR_ONLY\nTime: 12:00\nCompare: alpha-beta").Contains("So sánh: alpha-beta"),"Pair verification labels/value incorrect");
        Call("Configure",file);Require(T("Settings")=="Cài đặt","Saved language not restored");
        Require(!(bool)Call("Change","fr")!,"Unsupported language accepted");
        Require((bool)Call("Change","en")!,"English not saved");
        type.GetMethod("Bind",BindingFlags.Static|BindingFlags.NonPublic,null,[typeof(Control)],null)!.Invoke(null,[panel]);
        Require(title.Text=="Settings"&&status.Text=="Waiting for phone · 42s remaining","English source lost");
        Require(!Directory.GetFiles(root,"*.tmp").Any(),"Atomic preference temp left behind");
        string blocker=Path.Combine(root,"not-a-directory");File.WriteAllText(blocker,"retained");Call("Configure",Path.Combine(blocker,"language.json"));
        Require(!(bool)Call("Change","vi")!&&T("Settings")=="Cài đặt"&&File.ReadAllText(blocker)=="retained","Failed persistence did not preserve session/data");
        Call("Configure",file);Require(T("Settings")=="Settings","Failed write changed prior preference");
        using(var pairing=(Form)Activator.CreateInstance(assembly.GetType("PairingWindow",true)!,BindingFlags.Instance|BindingFlags.NonPublic,null,[root],null)!) {
            Call("Change","vi");
            Require(pairing.Text=="DEVDECK · Ghép đôi Android","Live window language did not change");
            Call("Change","en");Require(pairing.Text=="DEVDECK · Pair Android","Live English source lost");
        }
        string large=Path.Combine(root,"oversized.json");File.WriteAllText(large,new string('x',2048));Call("Configure",large);Require(T("Settings")=="Settings","Invalid preference did not fall back to English");
        File.WriteAllText(Path.Combine(root,"localization-result.json"),JsonSerializer.Serialize(new {status="PASS",scope="English/Vietnamese live window/templates/accessibility, atomic preference/restore/failure, unchanged text boxes/token/role/enabled state, technical identifiers; no shown forms or network",assertions}));
    }
}
