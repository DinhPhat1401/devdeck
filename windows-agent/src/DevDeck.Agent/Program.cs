using System.Net;
using System.Security.Cryptography;
using System.Text;

var builder = WebApplication.CreateBuilder(args);
builder.Logging.AddJsonConsole();
builder.Logging.AddFilter("Microsoft.AspNetCore", LogLevel.Warning);
if (!OperatingSystem.IsWindows() || !Environment.UserInteractive || System.Diagnostics.Process.GetCurrentProcess().SessionId == 0)
    throw new InvalidOperationException("Start the Agent from the logged-in Windows desktop.");
int minimum = builder.Configuration.GetValue("DEVDECK_MIN_BRIGHTNESS", 15);
if (minimum is < 1 or > 100) throw new InvalidOperationException("Invalid minimum brightness.");
builder.Services.AddSingleton<IAudioProvider, WindowsAudio>();
builder.Services.AddSingleton<IAudioSessionProvider, WindowsAudioSessions>();
builder.Services.AddSingleton<IMicrophoneProvider, WindowsMicrophone>();
builder.Services.AddSingleton<IMediaProvider, WindowsMediaControls>();
builder.Services.AddSingleton<IPerformanceProvider, GHelperPerformanceProvider>();
builder.Services.AddSingleton<IExternalDisplayProvider, WindowsDdcDisplays>();
builder.Services.AddSingleton<IDisplayProvider, WindowsDisplays>();
builder.Services.AddSingleton<IHardwareTelemetryProvider, LibreHardwareMonitorProvider>();
builder.Services.AddSingleton<HardwareTelemetryStore>();
builder.Services.AddHostedService<HardwareTelemetryCollector>();
builder.Services.AddSingleton<AdbTunnelManager>();
builder.Services.AddHostedService<AdbTunnelManager>(provider => provider.GetRequiredService<AdbTunnelManager>());
// A single explicit listener keeps hosting URL overrides from widening the interface.
if (builder.Configuration.GetSection("Kestrel:Endpoints").Exists())
    throw new InvalidOperationException("Custom Kestrel endpoints are disabled.");
int port = builder.Configuration.GetValue("DEVDECK_AGENT_PORT", 8765);
builder.WebHost.ConfigureKestrel(options => options.Listen(IPAddress.Loopback, port));

var token = builder.Configuration["DEVDECK_AGENT_TOKEN"];
if (string.IsNullOrWhiteSpace(token) || token.Length < 32)
    throw new InvalidOperationException("Set DEVDECK_AGENT_TOKEN to a random token of at least 32 characters.");

var expected = SHA256.HashData(Encoding.UTF8.GetBytes("Bearer " + token));
var app = builder.Build();
app.Use(async (context, next) =>
{
    var header = context.Request.Headers.Authorization.ToString();
    var actual = SHA256.HashData(Encoding.UTF8.GetBytes(header));
    if (!CryptographicOperations.FixedTimeEquals(expected, actual))
    {
        context.Response.StatusCode = StatusCodes.Status401Unauthorized;
        context.Response.Headers.WWWAuthenticate = "Bearer";
        return;
    }
    await next();
});
app.MapGet("/internal/health", () => Results.Ok(new { status = "UP" }));
app.MapGet("/internal/adb/status", (AdbTunnelManager adb) => Results.Ok(adb.Status()));
app.MapPost("/internal/shutdown", (IHostApplicationLifetime lifetime) =>
{
    _ = Task.Run(async () => { await Task.Delay(400); lifetime.StopApplication(); });
    return Results.Accepted();
});
Controls.Map(app, minimum);
app.Run();

public partial class Program { }
