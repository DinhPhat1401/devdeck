[System.Runtime.Versioning.SupportedOSPlatform("windows")]
public sealed class WindowsMediaControls : IMediaProvider
{
    private const ushort PreviousTrack = 0xB1;
    private const ushort PlayPause = 0xB3;
    private const ushort NextTrack = 0xB0;

    public FeatureCapability Capability()
    {
        var now = DateTimeOffset.UtcNow;
        var available = OperatingSystem.IsWindows() && Environment.UserInteractive &&
            System.Diagnostics.Process.GetCurrentProcess().SessionId != 0;
        return new FeatureCapability(available, available ?
            "Media key injection is available; the active player's response cannot be verified." :
            "Media keys require the logged-in interactive Windows session.", now);
    }

    public MediaCommandResult Send(string command)
    {
        var key = command switch
        {
            "play-pause" => PlayPause,
            "next" => NextTrack,
            "previous" => PreviousTrack,
            _ => throw new ArgumentException("Unsupported media command.")
        };
        if (!Capability().Available || !WindowsInput.SendMediaKey(key))
            return new MediaCommandResult(command, "unavailable", false, "Windows did not accept the media key input.");
        return new MediaCommandResult(command, "sent", false,
            "Command sent to the interactive session; player state is not confirmed.");
    }
}
