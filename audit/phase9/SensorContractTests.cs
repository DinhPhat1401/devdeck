// Audit-only reproduction: copy into the existing isolated Agent test project.
using System.Reflection;
using LibreHardwareMonitor.Hardware;
using Xunit;

public class Phase9SensorContractTests
{
    private static object? Invoke(string method, params object[] arguments) =>
        typeof(Program).Assembly.GetType("HardwareFeature")!
            .GetMethod(method, BindingFlags.Static | BindingFlags.NonPublic)!.Invoke(null, arguments);

    [Fact]
    public void NvidiaSmallDataMemorySensorMustBeRecognized() =>
        Assert.Equal("gpuMemoryUsage", Invoke("Category", HardwareType.GpuNvidia, SensorType.SmallData, "GPU Memory Used"));

    [Fact]
    public void DataUnitMustMatchPinnedLibraryWithoutValueConversion() =>
        Assert.Equal("GiB", Invoke("Unit", SensorType.Data));
}
