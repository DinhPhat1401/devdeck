using System.Text.Json.Nodes;
using Xunit;
public class HostConfigurationTests {
    [Theory][InlineData(1)][InlineData(2)]
    public void AcceptsKnownSchemasWithoutRewritingIdentity(int version) {
        string root=Path.Combine(Path.GetTempPath(),"devdeck-config-"+Guid.NewGuid().ToString("N")); Directory.CreateDirectory(root);
        File.WriteAllText(Path.Combine(root,"production.json"),"{\"version\":"+version+",\"extension\":\"preserved\"}");
        Assert.Equal("preserved",HostConfiguration.Read(root)["extension"]!.GetValue<string>());
    }
    [Fact] public void RejectsUnknownSchemaAndOversizedFile() {
        string root=Path.Combine(Path.GetTempPath(),"devdeck-config-"+Guid.NewGuid().ToString("N")); Directory.CreateDirectory(root); string path=Path.Combine(root,"production.json");
        File.WriteAllText(path,"{\"version\":999}"); Assert.Throws<InvalidDataException>(()=>HostConfiguration.Read(root));
        File.WriteAllText(path,new string(' ',65537)); Assert.Throws<InvalidDataException>(()=>HostConfiguration.Read(root));
    }
    [Fact] public void AdbSelectionRequiresStoppedProfileAndPreservesOtherFieldsWithBackup() {
        string root=Path.Combine(Path.GetTempPath(),"devdeck-config-"+Guid.NewGuid().ToString("N")); Directory.CreateDirectory(root);
        string path=Path.Combine(root,"production.json"),adb=Path.Combine(root,"adb.exe"); File.WriteAllText(adb,"test marker, never executed");
        File.WriteAllText(path,"{\"version\":2,\"extension\":\"preserved\"}");
        using(var lease=File.Open(Path.Combine(root,"owner.lock"),FileMode.OpenOrCreate,FileAccess.ReadWrite,FileShare.None)) Assert.Throws<IOException>(()=>HostConfiguration.ConfigureAdb(root,adb));
        Assert.False(Directory.Exists(Path.Combine(root,"backups")));
        HostConfiguration.ConfigureAdb(root,adb); Assert.Equal("preserved",HostConfiguration.Read(root)["extension"]!.GetValue<string>());
        Assert.Single(Directory.GetFiles(Path.Combine(root,"backups"))); Assert.Equal(adb,HostConfiguration.Read(root)["adbPath"]!.GetValue<string>());
        Assert.Throws<InvalidDataException>(()=>HostConfiguration.ConfigureAdb(root,"relative/adb.exe"));
    }
}
