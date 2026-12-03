using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Security.Cryptography;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Xunit;

public class HealthTests
{
    [Theory]
    [InlineData("missing", HttpStatusCode.Unauthorized)]
    [InlineData("wrong", HttpStatusCode.Unauthorized)]
    [InlineData("valid", HttpStatusCode.OK)]
    public async Task InternalHealthRequiresBearer(string credential, HttpStatusCode expected)
    {
        var token = Convert.ToHexString(RandomNumberGenerator.GetBytes(32));
        using var factory = new WebApplicationFactory<Program>().WithWebHostBuilder(
            builder => builder.UseSetting("DEVDECK_AGENT_TOKEN", token)
                .UseSetting("DEVDECK_AGENT_PORT", "0")
                .UseSetting("DEVDECK_ADB_SELECTION_FILE", Path.Combine(Path.GetTempPath(), "devdeck-agent-test-" + Guid.NewGuid().ToString("N"), "selection.json")));
        using var client = factory.CreateClient();
        if (credential != "missing")
            client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer",
                credential == "valid" ? token : Guid.NewGuid().ToString());

        using var response = await client.GetAsync("/internal/health");
        Assert.Equal(expected, response.StatusCode);
        if (expected == HttpStatusCode.OK)
        {
            var body = await response.Content.ReadFromJsonAsync<Dictionary<string, string>>();
            Assert.Equal("UP", body!["status"]);
        }
    }
}

public class AdbDevicesParserTests
{
    [Fact]
    public void ParseSeparatesAuthorizedUnauthorizedAndOfflineDevices()
    {
        var devices = AdbDevicesParser.Parse("""
            List of devices attached
            ABC123 device product:phone model:Pixel_6 device:oriole transport_id:3
            DEF456 unauthorized usb:1-1 product:phone model:Other device:other
            GHI789 offline product:phone model:Offline device:offline
            192.168.1.40:5555 device product:phone model:Wireless device:wireless
            emulator-5554 device product:sdk model:Emulator device:emu
            """);

        Assert.Equal(5, devices.Count);
        Assert.Equal("device", devices[0].State);
        Assert.Equal("unauthorized", devices[1].State);
        Assert.Equal("offline", devices[2].State);
    }

    [Theory]
    [InlineData("ABC123", true)]
    [InlineData("192.168.1.40:5555", false)]
    [InlineData("emulator-5554", false)]
    [InlineData("192.168.1.40", false)]
    public void UsbSelectionRejectsWirelessAndEmulatedSerials(string serial, bool expected)
    {
        Assert.Equal(expected, AdbDevicesParser.IsUsbCandidate(serial));
    }
}
