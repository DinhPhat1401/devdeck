using System.Runtime.CompilerServices;
using System.Text.Json;
using System.Text.RegularExpressions;

// UI-only preference. Protocol identifiers, user-entered data and credentials are never localized.
internal static class UiLanguage {
    private static readonly Dictionary<string,string> Catalog=LoadCatalog();
    private static readonly (Regex pattern,string value)[] Templates=Catalog.Where(p=>Regex.IsMatch(p.Key,@"\{\d+\}"))
        .Select(p=>(new Regex("^"+Regex.Replace(Regex.Escape(p.Key),@"\\\{(\d+)}",m=>"(?<p"+m.Groups[1].Value+">.*?)")+"$",RegexOptions.CultureInvariant,TimeSpan.FromMilliseconds(30)),p.Value)).ToArray();
    private static readonly ConditionalWeakTable<Control,Binding> Bindings=new();
    private static readonly ConditionalWeakTable<Control,MetadataBinding> Metadata=new();
    private static string? _file;
    internal static string Language { get; private set; }="en";
    internal static event Action? Changed;
    internal static void Configure(string file) {
        _file=file;
        Language="en";
        try { if(new FileInfo(file).Length>1024)return;using var json=JsonDocument.Parse(File.ReadAllText(file));Language=json.RootElement.GetProperty("language").GetString()=="vi"?"vi":"en"; }
        catch(Exception) { Language="en"; }
    }
    private static Dictionary<string,string> LoadCatalog() {
        using var stream=typeof(UiLanguage).Assembly.GetManifestResourceStream("DevDeck.Localization.vi.json")??throw new InvalidDataException("Localization resource missing");
        return JsonSerializer.Deserialize<Dictionary<string,string>>(stream)??throw new InvalidDataException("Invalid localization resource");
    }
    internal static string T(string source) {
        if(Language!="vi"||string.IsNullOrWhiteSpace(source))return source;
        string key=source.Trim(), translated;
        if(Catalog.TryGetValue(key,out var exact))translated=exact;
        else {
            translated=key;
            foreach(var (pattern,value) in Templates) {
                Match match;
                try { match=pattern.Match(key); }catch(RegexMatchTimeoutException){continue;}
                if(!match.Success)continue;
                translated=Regex.Replace(value,@"\{(\d+)}",m=>match.Groups["p"+m.Groups[1].Value].Value);break;
            }
        }
        return source[..(source.Length-source.TrimStart().Length)]+translated+source[source.TrimEnd().Length..];
    }
    internal static bool Change(string language) {
        if(language is not ("en" or "vi"))return false;
        bool saved=false;string? temporary=null;
        try {
            if(_file!=null){Directory.CreateDirectory(Path.GetDirectoryName(_file)!);temporary=_file+"."+Guid.NewGuid().ToString("N")+".tmp";File.WriteAllText(temporary,JsonSerializer.Serialize(new {version=1,language}));File.Move(temporary,_file,true);saved=true;}
        }catch(IOException){}catch(UnauthorizedAccessException){}
        finally {if(temporary!=null&&File.Exists(temporary))try{File.Delete(temporary);}catch(IOException){}catch(UnauthorizedAccessException){} }
        Language=language;Changed?.Invoke();return saved;
    }
    internal static void Bind(Control control) {
        Metadata.GetValue(control,c=>new MetadataBinding(c)).Refresh();
        // Text boxes contain editable names, paths, diagnostics or secrets. Never touch their values.
        if(control is Label or ButtonBase or Form) {
            var binding=Bindings.GetValue(control,c=>new Binding(c));binding.Refresh();
        }
        foreach(Control child in control.Controls)Bind(child);
    }
    private sealed class MetadataBinding {
        private readonly Control _control;
        private readonly string? _name,_description;
        internal MetadataBinding(Control control){_control=control;_name=control.AccessibleName;_description=control.AccessibleDescription;}
        internal void Refresh(){_control.AccessibleName=_name==null?null:T(_name);_control.AccessibleDescription=_description==null?null:T(_description);}
    }
    private sealed class Binding {
        private readonly Control _control;
        private string _source;
        private bool _updating;
        internal Binding(Control control) {
            _control=control;_source=control.Text;
            control.TextChanged+=(_,_)=>{if(_updating)return;_source=control.Text;Refresh();};
        }
        internal void Refresh() {if(_control.IsDisposed)return;_updating=true;try{_control.Text=T(_source);}finally{_updating=false;}}
    }
    internal static void Bind(ToolStripItem item) {
        string source=item.Text??"";bool updating=false;
        void Refresh(){updating=true;try{item.Text=T(source);}finally{updating=false;}}
        void ChangeText(object? sender,EventArgs e){if(updating)return;source=item.Text??"";Refresh();}
        item.TextChanged+=ChangeText;
        Changed+=Refresh;
        item.Disposed+=(_,_)=>{Changed-=Refresh;item.TextChanged-=ChangeText;};
        if(item is ToolStripDropDownItem parent)foreach(ToolStripItem child in parent.DropDownItems)Bind(child);
        Refresh();
    }
    private sealed record Choice(string Code,string Name);
    internal static ComboBox Picker() {
        var picker=new ComboBox { DropDownStyle=ComboBoxStyle.DropDownList,Width=160,DisplayMember="Name",AccessibleName="Language / Ngôn ngữ" };
        picker.Items.AddRange([new Choice("en","English"),new Choice("vi","Tiếng Việt")]);
        bool updating=false;
        void Refresh(){updating=true;picker.SelectedIndex=Language=="vi"?1:0;updating=false;}
        Refresh();Changed+=Refresh;picker.Disposed+=(_,_)=>Changed-=Refresh;
        picker.SelectedIndexChanged+=(_,_)=>{if(updating||picker.SelectedItem is not Choice choice)return;if(!Change(choice.Code))UiDialogs.Show("Language changed for this session. Preferences could not be saved.");};
        return picker;
    }
}

internal static class UiDialogs {
    internal static DialogResult Show(string text,string caption="DEVDECK",MessageBoxButtons buttons=MessageBoxButtons.OK,MessageBoxIcon icon=MessageBoxIcon.None,MessageBoxDefaultButton defaultButton=MessageBoxDefaultButton.Button1)
        =>MessageBox.Show(UiLanguage.T(text),UiLanguage.T(caption),buttons,icon,defaultButton);
    internal static DialogResult Show(IWin32Window owner,string text,string caption="DEVDECK",MessageBoxButtons buttons=MessageBoxButtons.OK,MessageBoxIcon icon=MessageBoxIcon.None,MessageBoxDefaultButton defaultButton=MessageBoxDefaultButton.Button1)
        =>MessageBox.Show(owner,UiLanguage.T(text),UiLanguage.T(caption),buttons,icon,defaultButton);
}
