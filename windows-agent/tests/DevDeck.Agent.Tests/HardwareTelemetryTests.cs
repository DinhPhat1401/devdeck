using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.Extensions.DependencyInjection;
using Xunit;

public class HardwareTelemetryTests
{
    private sealed class FakeTelemetry : IHardwareTelemetryProvider
    {
        public HardwareSensorsSnapshot Sample()
        {
            var sampledAt = DateTimeOffset.UtcNow;
            var capabilities = new Dictionary<string, SensorAvailability>
            {
                ["cpuTemperature"] = new("available", null, sampledAt),
                ["gpuTemperature"] = new("unavailable", "No supported GPU sensor.", sampledAt)
            };
            return new HardwareSensorsSnapshot(sampledAt,
                [new SensorReading("/intel/cpu/0/temp/0", "/intel/cpu/0", "Test CPU", "Cpu", "Package", "cpuTemperature", "°C", 51.5, "available", sampledAt, null)],
                capabilities);
        }
    }

    [Fact]
    public async Task AuthenticatedInternalRouteReturnsSensorIdsValuesAndAvailability()
    {
        var token = Guid.NewGuid().ToString("N") + Guid.NewGuid().ToString("N");
        using var factory = new WebApplicationFactory<Program>().WithWebHostBuilder(builder =>
            builder.UseSetting("DEVDECK_AGENT_TOKEN", token).UseSetting("DEVDECK_AGENT_PORT", "0")
                .ConfigureServices(services => services.AddSingleton<IHardwareTelemetryProvider, FakeTelemetry>()));
        using var client = factory.CreateClient();

        using var anonymous = await client.GetAsync("/internal/hardware/sensors");
        Assert.Equal(HttpStatusCode.Unauthorized, anonymous.StatusCode);
        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", token);

        var body = await client.GetFromJsonAsync<HardwareSensorsSnapshot>("/internal/hardware/sensors");
        Assert.NotNull(body);
        Assert.Equal("/intel/cpu/0/temp/0", body.Sensors.Single().Id);
        Assert.Equal("°C", body.Sensors.Single().Unit);
        Assert.Equal(51.5, body.Sensors.Single().Value);
        Assert.Equal("unavailable", body.Capabilities["gpuTemperature"].Status);
    }
}
