using Microsoft.Extensions.Configuration;
using Xunit;

[System.Runtime.Versioning.SupportedOSPlatform("windows")]
public class CompatibilityTests {
    private sealed class Identity(string? value) : IHostHardwareIdentity { public string? Manufacturer => value; }
    [Theory]
    [InlineData("Dell Inc.")][InlineData("HP")][InlineData("LENOVO")][InlineData("Acer")][InlineData("Custom desktop")]
    public void NonAsusNeverRequiresGHelper(string vendor) {
        var state=new GHelperPerformanceProvider(new Identity(vendor)).Read();
        Assert.False(state.Capability.Available); Assert.Equal("UNSUPPORTED",state.Capability.Status); Assert.Empty(state.SupportedProfiles);
    }
    [Fact] public void UnknownManufacturerDoesNotGuess() { Assert.Equal("UNKNOWN",new GHelperPerformanceProvider(new Identity(null)).Read().Capability.Status); }
    [Fact] public void RecognizesVendorWithoutCpuOrGpuAssumptions() { Assert.True(WindowsHardwareIdentity.IsAsus("ASUSTeK COMPUTER INC.")); Assert.True(WindowsHardwareIdentity.IsAsus("ASUS")); Assert.False(WindowsHardwareIdentity.IsAsus("not ASUS")); }
    [Fact] public void ClassifiesPermissionAndUnsupportedSeparately() { Assert.Equal(CapabilityState.PERMISSION_REQUIRED,HardwareCapabilityRegistry.Error(new UnauthorizedAccessException())); Assert.Equal(CapabilityState.UNSUPPORTED,HardwareCapabilityRegistry.Error(new NotSupportedException())); }
    [Fact] public void CachedRegistryDoesNotCallHardwareAndPreservesZero() {
        var demand=new HardwareDemand(TimeProvider.System,HardwareDemand.GpuMode.DISABLED); demand.Renew(HardwareDemand.ResourceMode.ACTIVE);
        var registry=new HardwareCapabilityRegistry(new HardwareTelemetryStore(),demand,new ConfigurationBuilder().Build()); var provider=new ZeroAudio();
        Assert.Equal(0,registry.Audio(provider).Volume);
        for(int i=0;i<20;i++) Assert.Equal("SUPPORTED",registry.Snapshot().Single(c=>c.Id=="audio.master").Status);
        Assert.Equal(1,provider.Reads);
        Assert.Equal("DISABLED_BY_CONFIGURATION",registry.Snapshot().Single(c=>c.Id=="sensor.gpuUtilization").Status);
        Assert.Equal("UNKNOWN",registry.Snapshot().Single(c=>c.Id=="performance.asus.profile").Status);
    }
    private sealed class ZeroAudio : IAudioProvider { public int Reads; public AudioState Read() { Reads++; return new([],"external-endpoint",0,false); } public AudioState Set(int? volume,bool? muted)=>throw new NotSupportedException(); }
}
