using NAudio.CoreAudioApi;

public sealed class WindowsAudio : IAudioProvider {
    public AudioState Read() {
        using var endpoints = new MMDeviceEnumerator();
        var devices = new List<Playback>();
        foreach (var device in endpoints.EnumerateAudioEndPoints(DataFlow.Render, DeviceState.Active)) {
            using (device) devices.Add(new Playback(device.ID, device.FriendlyName));
        }
        if (!endpoints.HasDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia))
            return new AudioState(devices.ToArray(), null, null, null);
        using var current = endpoints.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
        return new AudioState(devices.ToArray(), current.ID, (int)Math.Round(current.AudioEndpointVolume.MasterVolumeLevelScalar * 100), current.AudioEndpointVolume.Mute);
    }

    public AudioState Set(int? volume, bool? muted) {
        using var endpoints = new MMDeviceEnumerator();
        using var current = endpoints.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
        if (volume.HasValue) current.AudioEndpointVolume.MasterVolumeLevelScalar = volume.Value / 100f;
        if (muted.HasValue) current.AudioEndpointVolume.Mute = muted.Value;
        var actual = Read();
        if (actual.DefaultId != current.ID || (volume.HasValue && volume != actual.Volume) || (muted.HasValue && muted != actual.Muted))
            throw new InvalidOperationException("Playback state changed before verification.");
        return actual;
    }
}
