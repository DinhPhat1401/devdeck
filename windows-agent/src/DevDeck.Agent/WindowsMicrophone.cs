using NAudio.CoreAudioApi;

[System.Runtime.Versioning.SupportedOSPlatform("windows")]
public sealed class WindowsMicrophone : IMicrophoneProvider
{
    public MicrophoneState Read()
    {
        var sampledAt = DateTimeOffset.UtcNow;
        try
        {
            using var enumerator = new MMDeviceEnumerator();
            if (!enumerator.HasDefaultAudioEndpoint(DataFlow.Capture, Role.Communications))
                return Unavailable(sampledAt, "No default microphone is available.");
            using var device = enumerator.GetDefaultAudioEndpoint(DataFlow.Capture, Role.Communications);
            var muted = device.AudioEndpointVolume.Mute;
            return new MicrophoneState(new FeatureCapability(true, null, sampledAt),
                new Playback(device.ID, device.FriendlyName), muted);
        }
        catch (Exception ex) when (ex is InvalidOperationException or NotSupportedException or System.Runtime.InteropServices.ExternalException or UnauthorizedAccessException)
        {
            return Unavailable(sampledAt, "The current microphone does not expose a readable mute control.");
        }
    }

    public MicrophoneState SetMuted(bool muted)
    {
        using var enumerator = new MMDeviceEnumerator();
        if (!enumerator.HasDefaultAudioEndpoint(DataFlow.Capture, Role.Communications))
            throw new InvalidOperationException("No default microphone is available.");
        using var device = enumerator.GetDefaultAudioEndpoint(DataFlow.Capture, Role.Communications);
        device.AudioEndpointVolume.Mute = muted;
        var actual = Read();
        if (actual.DefaultDevice?.Id != device.ID || actual.Muted != muted)
            throw new InvalidOperationException("Microphone mute state was not confirmed.");
        return actual;
    }

    private static MicrophoneState Unavailable(DateTimeOffset sampledAt, string reason) =>
        new(new FeatureCapability(false, reason, sampledAt), null, null);
}
