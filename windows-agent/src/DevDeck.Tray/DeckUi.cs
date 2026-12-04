// Native presentation helpers. Actions remain owned by the existing clients/supervisor.
internal static class DeckUi {
    internal static FlowLayoutPanel Page(Form form, string section, string title, string description) {
        var page = new FlowLayoutPanel { Dock=DockStyle.Fill, FlowDirection=FlowDirection.TopDown, WrapContents=false, AutoScroll=true, Padding=new Padding(24) };
        form.Controls.Add(page);
        Header(page,section,title,description);
        return page;
    }
    internal static void Header(Control parent,string section,string title,string description) {
        parent.Controls.Add(new Label { AutoSize=true, Text=section.ToUpperInvariant(), Tag="accent" });
        parent.Controls.Add(new Label { AutoSize=true, Text=title, Tag="heading" });
        parent.Controls.Add(new Label { AutoSize=true, Text=description, MaximumSize=new Size(700,0) });
    }
    internal static void Field(Control parent,string label,Control input,string? hint=null) {
        parent.Controls.Add(new Label { Text=label,AutoSize=true });
        input.AccessibleName=label;
        parent.Controls.Add(input);
        if(hint!=null) parent.Controls.Add(new Label { Text=hint,AutoSize=true,MaximumSize=new Size(680,0) });
    }
    internal static void Section(Control parent,string title,string description) {
        parent.Controls.Add(new Label { AutoSize=true,Text=title,Tag="section",Padding=new Padding(0,12,0,0) });
        parent.Controls.Add(new Label { AutoSize=true,Text=description,MaximumSize=new Size(700,0) });
    }
    internal static Label Status(Control parent,string text) {
        var status=new Label { AutoSize=true,Text=text,MaximumSize=new Size(700,0),AccessibleDescription="Operation status",Padding=new Padding(0,10,0,10) };
        parent.Controls.Add(status);return status;
    }
    internal static FlowLayoutPanel Actions(Control parent) {
        var panel=new FlowLayoutPanel { AutoSize=true,WrapContents=true,Tag="actions",Margin=new Padding(0,12,0,4) };
        parent.Controls.Add(panel);return panel;
    }
    internal static void CloseButton(Form form,Control parent) {
        var close=new Button { Text="Close",AutoSize=true,DialogResult=DialogResult.Cancel };
        parent.Controls.Add(close);form.CancelButton=close;
    }
}
