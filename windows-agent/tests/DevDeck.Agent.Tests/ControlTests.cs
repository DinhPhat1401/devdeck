using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.Extensions.DependencyInjection;
using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using Xunit;

public class ControlTests {
    private const string DisplayId = "0123456789ABCDEF01234567";
    private sealed class FakeHardware : IAudioProvider, IDisplayProvider, IAudioSessionProvider,
        IMicrophoneProvider, IMediaProvider, IPerformanceProvider, IExternalDisplayProvider {
        public AudioState Read() => new([], "test", 35, false);
        public AudioState Set(int? volume, bool? muted) => Read() with { Volume = volume ?? 35, Muted = muted ?? false };
        public Panel[] Read(int min) => [new(DisplayId, 45, true, min)];
        public Panel[] Set(string id, int value, int min) => [new(id, value, true, min)];
        private AudioSessionsState Sessions() => new(new(true, null, DateTimeOffset.UtcNow), "device", [new("ABCDEF0123456789ABCDEF01", 42, "editor", "Editor", 40, false)]);
        AudioSessionsState IAudioSessionProvider.Read() => Sessions();
        public AudioSessionsState SetVolume(string id, int value) => Sessions() with { Sessions = [Sessions().Sessions[0] with { Volume = value }] };
        private MicrophoneState Microphone() => new(new(true, null, DateTimeOffset.UtcNow), new("mic", "Microphone"), false);
        MicrophoneState IMicrophoneProvider.Read() => Microphone();
        public MicrophoneState SetMuted(bool muted) => Microphone() with { Muted = muted };
        public FeatureCapability Capability() => new(true, null, DateTimeOffset.UtcNow);
        public MediaCommandResult Send(string command) => new(command, "sent", false, "Player response is not confirmed.");
        PerformanceState IPerformanceProvider.Read() => new(new(false, "Not configured", DateTimeOffset.UtcNow), null, null, []);
        public ProfileCommandResult SetProfile(string profile) => new(profile, "unavailable", false, null, null, "Not configured.");
        Panel[] IExternalDisplayProvider.Read(int min) => [];
        Panel[] IExternalDisplayProvider.Set(string id, int value, int min) => throw new NotSupportedException();
    }

    [Theory]
    [InlineData("/internal/audio/volume", "volume", 101, 400)]
    [InlineData("/internal/audio/volume", "volume", 60, 200)]
    [InlineData("/internal/displays/0123456789ABCDEF01234567/brightness", "brightness", 14, 400)]
    [InlineData("/internal/displays/0123456789ABCDEF01234567/brightness", "brightness", 40, 200)]
    public async Task EnforcesControlBounds(string path, string field, int value, int code) {
        var token = Guid.NewGuid().ToString();
        using var app = new WebApplicationFactory<Program>().WithWebHostBuilder(b =>
            b.UseSetting("DEVDECK_AGENT_TOKEN", token).UseSetting("DEVDECK_AGENT_PORT", "0")
                .UseSetting("DEVDECK_ADB_SELECTION_FILE", Path.Combine(Path.GetTempPath(), "devdeck-agent-test-" + Guid.NewGuid().ToString("N"), "selection.json"))
                .UseSetting("DEVDECK_MIN_BRIGHTNESS","15").ConfigureServices(s => {
                s.AddSingleton<IAudioProvider>(new FakeHardware());
                s.AddSingleton<IDisplayProvider>(new FakeHardware());
                s.AddSingleton<IAudioSessionProvider>(new FakeHardware());
                s.AddSingleton<IMicrophoneProvider>(new FakeHardware());
                s.AddSingleton<IMediaProvider>(new FakeHardware());
                s.AddSingleton<IPerformanceProvider>(new FakeHardware());
                s.AddSingleton<IExternalDisplayProvider>(new FakeHardware());
            }));
        using var client = app.CreateClient();
        using var unauthorized = await client.PutAsJsonAsync(path, new Dictionary<string,int>{{field,value}});
        Assert.Equal(HttpStatusCode.Unauthorized, unauthorized.StatusCode);
        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer",token);
        using var result = await client.PutAsJsonAsync(path, new Dictionary<string,int>{{field,value}});
        Assert.Equal(code, (int)result.StatusCode);
        if (code == 200 && field == "volume") Assert.Equal(value, (await result.Content.ReadFromJsonAsync<AudioState>())!.Volume);
    }

    [Fact]
    public async Task SensitiveControlRoutesRequireAuthenticationAndReportCommandStatus() {
        var token = Guid.NewGuid().ToString();
        using var app = new WebApplicationFactory<Program>().WithWebHostBuilder(b =>
            b.UseSetting("DEVDECK_AGENT_TOKEN", token).UseSetting("DEVDECK_AGENT_PORT", "0")
                .UseSetting("DEVDECK_ADB_SELECTION_FILE", Path.Combine(Path.GetTempPath(), "devdeck-agent-test-" + Guid.NewGuid().ToString("N"), "selection.json"))
                .ConfigureServices(s => {
                    s.AddSingleton<IAudioSessionProvider>(new FakeHardware());
                    s.AddSingleton<IMicrophoneProvider>(new FakeHardware());
                    s.AddSingleton<IMediaProvider>(new FakeHardware());
                    s.AddSingleton<IPerformanceProvider>(new FakeHardware());
                    s.AddSingleton<IExternalDisplayProvider>(new FakeHardware());
                }));
        using var client = app.CreateClient();
        using var denied = await client.PostAsync("/internal/media/next", null);
        Assert.Equal(HttpStatusCode.Unauthorized, denied.StatusCode);
        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", token);
        using var invalid = await client.PostAsync("/internal/media/arbitrary", null);
        Assert.Equal(HttpStatusCode.BadRequest, invalid.StatusCode);
        using var response = await client.PostAsync("/internal/media/next", null);
        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        var result = await response.Content.ReadFromJsonAsync<MediaCommandResult>();
        Assert.Equal("sent", result!.Status);
        Assert.False(result.Confirmed);
    }
}
