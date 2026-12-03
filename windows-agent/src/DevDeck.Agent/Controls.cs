public record Playback(string Id, string Name);
public record AudioState(Playback[] Devices, string? DefaultId, int? Volume, bool? Muted);
public record Panel(string Id, int? Brightness, bool Writable, int Minimum, string Kind = "internal", string? Name = null, string? Reason = null);
public record VolumeRequest(int? Volume);
public record MuteRequest(bool? Muted);
public record BrightnessRequest(int? Brightness);
public record SessionVolumeRequest(int? Volume);
public record MicrophoneMuteRequest(bool? Muted);
public record ProfileRequest(string? Profile);
public record FeatureCapability(bool Available, string? Reason, DateTimeOffset CheckedAt) {
    public string Status { get; init; } = Available ? "SUPPORTED" : "TEMPORARILY_UNAVAILABLE";
}
public record AudioSessionItem(string Id, uint ProcessId, string ProcessName, string DisplayName, int Volume, bool Muted);
public record AudioSessionsState(FeatureCapability Capability, string? DeviceId, AudioSessionItem[] Sessions);
public record MicrophoneState(FeatureCapability Capability, Playback? DefaultDevice, bool? Muted);
public record PerformanceState(FeatureCapability Capability, string? InstalledVersion, string? ActiveProfile, string[] SupportedProfiles);
public record ProfileCommandResult(string RequestedProfile, string Status, bool Confirmed, string? ActiveProfile,
    string? InstalledVersion, string Message);
public record MediaCommandResult(string Command, string Status, bool Confirmed, string Message);
public record ControlCapabilities(FeatureCapability AudioSessions, FeatureCapability MicrophoneMute,
    FeatureCapability MediaControls, FeatureCapability PerformanceProfiles, FeatureCapability ExternalDisplayBrightness);

public interface IAudioProvider {
    AudioState Read();
    AudioState Set(int? volume, bool? muted);
}
public interface IAudioSessionProvider {
    AudioSessionsState Read();
    AudioSessionsState SetVolume(string id, int value);
}
public interface IMicrophoneProvider {
    MicrophoneState Read();
    MicrophoneState SetMuted(bool muted);
}
public interface IMediaProvider {
    FeatureCapability Capability();
    MediaCommandResult Send(string command);
}
public interface IPerformanceProvider {
    PerformanceState Read();
    ProfileCommandResult SetProfile(string profile);
}
public interface IExternalDisplayProvider {
    Panel[] Read(int minimum);
    Panel[] Set(string id, int value, int minimum);
}
public interface IDisplayProvider {
    Panel[] Read(int minimum);
    Panel[] Set(string id, int value, int minimum);
}
public static class Controls {
    public static void Map(WebApplication app, int minimum) {
        var group = app.MapGroup("/internal");
        group.AddEndpointFilter(async (ctx, next) => {
            try { return await next(ctx); }
            catch (KeyNotFoundException) { return Results.NotFound(); }
            catch (InvalidOperationException) { return Results.Conflict(); }
            catch (Exception ex) when (ex is System.Runtime.InteropServices.ExternalException or System.Management.ManagementException or UnauthorizedAccessException or IOException or System.ComponentModel.Win32Exception) {
                return Results.StatusCode(503);
            }
        });
        group.MapGet("/audio", (IAudioProvider p, HardwareCapabilityRegistry registry) => registry.Audio(p));
        group.MapGet("/audio/sessions", (IAudioSessionProvider p) => p.Read());
        group.MapPut("/audio/sessions/{id}/volume", (string id, SessionVolumeRequest r, IAudioSessionProvider p) =>
            IsOpaqueId(id) && r.Volume is >= 0 and <= 100 ? Results.Ok(p.SetVolume(id, r.Volume.Value)) : Results.BadRequest());
        group.MapGet("/microphone", (IMicrophoneProvider p) => p.Read());
        group.MapPut("/microphone/mute", (MicrophoneMuteRequest r, IMicrophoneProvider p) =>
            r.Muted.HasValue ? Results.Ok(p.SetMuted(r.Muted.Value)) : Results.BadRequest());
        group.MapGet("/hardware/sensors", (HardwareTelemetryStore store) => store.Latest);
        group.MapPut("/audio/volume", (VolumeRequest r, IAudioProvider p) => r.Volume is >= 0 and <= 100 ? Results.Ok(p.Set(r.Volume, null)) : Results.BadRequest());
        group.MapPut("/audio/mute", (MuteRequest r, IAudioProvider p) => r.Muted.HasValue ? Results.Ok(p.Set(null, r.Muted)) : Results.BadRequest());
        group.MapGet("/displays", (IDisplayProvider p, HardwareCapabilityRegistry registry) => registry.Displays(p, minimum));
        group.MapPut("/displays/{id}/brightness", (string id, BrightnessRequest r, IDisplayProvider p) =>
            IsOpaqueId(id) && r.Brightness is int value && value >= minimum && value <= 100 ? Results.Ok(p.Set(id, value, minimum)) : Results.BadRequest());
        group.MapGet("/performance", (IPerformanceProvider p, HardwareCapabilityRegistry registry) => registry.Feature("performance.asus.profile", p.Read, value => value.Capability));
        group.MapPost("/performance/profile", (ProfileRequest r, IPerformanceProvider p) =>
            r.Profile is not null && IsProfile(r.Profile) ? Results.Ok(p.SetProfile(r.Profile)) : Results.BadRequest());
        group.MapGet("/media", (IMediaProvider p) => new { capability = p.Capability() });
        group.MapPost("/media/{command}", (string command, IMediaProvider p) =>
            IsMediaCommand(command) ? Results.Ok(p.Send(command)) : Results.BadRequest());
        group.MapGet("/capabilities", (IAudioSessionProvider sessions, IMicrophoneProvider microphone,
            IMediaProvider media, IPerformanceProvider performance, IExternalDisplayProvider displays) =>
            new ControlCapabilities(sessions.Read().Capability, microphone.Read().Capability, media.Capability(),
                performance.Read().Capability, Availability(displays.Read(minimum))));
    }

    private static bool IsOpaqueId(string id) => System.Text.RegularExpressions.Regex.IsMatch(id, "^[A-F0-9]{24}$");
    private static bool IsProfile(string profile) => profile is "silent" or "balanced" or "turbo";
    private static bool IsMediaCommand(string command) => command is "play-pause" or "next" or "previous";
    private static FeatureCapability Availability(Panel[] panels) => new(panels.Any(p => p.Kind == "external" && p.Writable),
        panels.Any(p => p.Kind == "external" && p.Writable) ? null : "No external display reports writable DDC/CI brightness.", DateTimeOffset.UtcNow);
}
