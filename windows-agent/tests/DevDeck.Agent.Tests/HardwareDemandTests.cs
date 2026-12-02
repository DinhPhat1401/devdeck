using Xunit;

public class HardwareDemandTests
{
    private sealed class TestClock : TimeProvider
    {
        public DateTimeOffset Now = DateTimeOffset.UnixEpoch;
        public override DateTimeOffset GetUtcNow() => Now;
    }

    [Fact]
    public void LeaseExpiresAndGpuIsConservativeUnlessExplicitlyEnabled()
    {
        var time = new TestClock();
        var demand = new HardwareDemand(time, HardwareDemand.GpuMode.AUTO);
        Assert.Equal(HardwareDemand.ResourceMode.STANDBY, demand.Mode);
        demand.Renew(HardwareDemand.ResourceMode.ACTIVE);
        Assert.Equal(HardwareDemand.ResourceMode.ACTIVE, demand.Mode);
        Assert.False(demand.GpuEnabled(demand.Mode));
        time.Now = time.Now.AddSeconds(16);
        Assert.Equal(HardwareDemand.ResourceMode.STANDBY, demand.Mode);
        var enabled = new HardwareDemand(time, HardwareDemand.GpuMode.ALWAYS_ENABLED);
        enabled.Renew(HardwareDemand.ResourceMode.ECO);
        Assert.True(enabled.GpuEnabled(enabled.Mode));
        enabled.Renew(HardwareDemand.ResourceMode.PAUSED);
        Assert.False(enabled.GpuEnabled(enabled.Mode));
    }
}
