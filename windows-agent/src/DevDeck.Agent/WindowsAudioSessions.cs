using System.Diagnostics;
using System.Security.Cryptography;
using System.Text;
using NAudio.CoreAudioApi;
using NAudio.CoreAudioApi.Interfaces;

[System.Runtime.Versioning.SupportedOSPlatform("windows")]
public sealed class WindowsAudioSessions : IAudioSessionProvider
{
    public AudioSessionsState Read()
    {
        var sampledAt = DateTimeOffset.UtcNow;
        try
        {
            using var enumerator = new MMDeviceEnumerator();
            if (!enumerator.HasDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia))
                return Unavailable(sampledAt, "No default playback device is available.");
            using var device = enumerator.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
            var manager = device.AudioSessionManager;
            try
            {
                var sessions = new List<AudioSessionItem>();
                var collection = manager.Sessions;
                for (int index = 0; index < collection.Count; index++)
                {
                    using var session = collection[index];
                    if (session.State != AudioSessionState.AudioSessionStateActive) continue;
                    try
                    {
                        var processId = session.GetProcessID;
                        var processName = ProcessName(processId);
                        var displayName = session.DisplayName;
                        if (string.IsNullOrWhiteSpace(displayName)) displayName = processName;
                        var volume = session.SimpleAudioVolume;
                        sessions.Add(new AudioSessionItem(Id(device.ID, session.GetSessionInstanceIdentifier), processId,
                            processName, displayName, (int)Math.Round(volume.Volume * 100), volume.Mute));
                    }
                    catch (Exception ex) when (ex is ArgumentException or InvalidOperationException or System.Runtime.InteropServices.ExternalException)
                    {
                        // The process can close its audio session while this snapshot is being read.
                    }
                }
                return new AudioSessionsState(new FeatureCapability(true, null, sampledAt), device.ID, sessions.ToArray());
            }
            finally { manager.Dispose(); }
        }
        catch (Exception ex) when (ex is InvalidOperationException or System.Runtime.InteropServices.ExternalException or UnauthorizedAccessException)
        {
            return Unavailable(sampledAt, "Audio session enumeration is unavailable for the current playback device.");
        }
    }

    public AudioSessionsState SetVolume(string id, int value)
    {
        if (value is < 0 or > 100 || !System.Text.RegularExpressions.Regex.IsMatch(id, "^[A-F0-9]{24}$"))
            throw new ArgumentException("Invalid audio session request.");

        using var enumerator = new MMDeviceEnumerator();
        using var device = enumerator.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
        var manager = device.AudioSessionManager;
        try
        {
            var collection = manager.Sessions;
            for (int index = 0; index < collection.Count; index++)
            {
                using var session = collection[index];
                if (session.State != AudioSessionState.AudioSessionStateActive || Id(device.ID, session.GetSessionInstanceIdentifier) != id) continue;
                session.SimpleAudioVolume.Volume = value / 100f;
                var actual = (int)Math.Round(session.SimpleAudioVolume.Volume * 100);
                if (actual != value) throw new InvalidOperationException("Application audio volume was not confirmed.");
                return Read();
            }
            throw new KeyNotFoundException("Audio session is no longer active.");
        }
        finally { manager.Dispose(); }
    }

    private static string ProcessName(uint id)
    {
        if (id == 0) return "System";
        try { using var process = Process.GetProcessById(checked((int)id)); return process.ProcessName; }
        catch (Exception ex) when (ex is ArgumentException or InvalidOperationException) { return "Application"; }
    }

    private static string Id(string deviceId, string instanceId) => Convert.ToHexString(
        SHA256.HashData(Encoding.UTF8.GetBytes(deviceId + "|" + instanceId)))[..24];

    private static AudioSessionsState Unavailable(DateTimeOffset sampledAt, string reason) =>
        new(new FeatureCapability(false, reason, sampledAt), null, []);
}
