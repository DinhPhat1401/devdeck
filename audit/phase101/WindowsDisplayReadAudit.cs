using Xunit;
public class WindowsDisplayReadAudit {
 private sealed class NoExternal : IExternalDisplayProvider { public Panel[] Read(int min)=>[]; public Panel[] Set(string id,int value,int min)=>throw new NotSupportedException(); }
 [Fact] public void ActualWindowsReadMustHandleDocumentedUnsignedInternalTechnology() {
  var provider=new WindowsDisplays(new NoExternal());
  var failure=Record.Exception(()=>provider.Read(15));
  Assert.Null(failure);
 }
}
