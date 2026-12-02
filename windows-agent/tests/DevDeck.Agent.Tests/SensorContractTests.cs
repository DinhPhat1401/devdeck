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

    [Theory]
    [InlineData(HardwareType.GpuNvidia)]
    [InlineData(HardwareType.GpuIntel)]
    [InlineData(HardwareType.GpuAmd)]
    public void MemoryUsageDoesNotSelectTotalOrFreeCapacity(HardwareType gpu)
    {
        Assert.Equal("gpuMemoryUsage", Invoke("Category", gpu, SensorType.SmallData, "D3D Dedicated Memory Used"));
        Assert.Null(Invoke("Category", gpu, SensorType.SmallData, "GPU Memory Free"));
        Assert.Null(Invoke("Category", gpu, SensorType.SmallData, "GPU Memory Total"));
        Assert.Equal("MiB", Invoke("Unit", SensorType.SmallData));
    }
}
