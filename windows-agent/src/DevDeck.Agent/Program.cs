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
builder.Services.AddSingleton<IHostHardwareIdentity, WindowsHardwareIdentity>();
builder.Services.AddSingleton<IPerformanceProvider, GHelperPerformanceProvider>();
builder.Services.AddSingleton<HardwareCapabilityRegistry>();
builder.Services.AddSingleton<WindowsApplicationDiscovery>();
builder.Services.AddSingleton<IExternalDisplayProvider, WindowsDdcDisplays>();
builder.Services.AddSingleton<IDisplayProvider, WindowsDisplays>();
builder.Services.AddSingleton<IHardwareTelemetryProvider, LibreHardwareMonitorProvider>();
builder.Services.AddSingleton<HardwareTelemetryStore>();
builder.Services.AddSingleton<HardwareDemand>();
builder.Services.AddSingleton<AgentRuntime>();
builder.Services.AddHostedService<HardwareTelemetryCollector>();
builder.Services.AddSingleton<WindowsNetworkPolicy>();
builder.Services.AddHostedService<WindowsNetworkPolicy>(provider => provider.GetRequiredService<WindowsNetworkPolicy>());
builder.Services.AddSingleton<IAdbCommands, AdbCommands>();
builder.Services.AddSingleton<AdbTunnelManager>();
builder.Services.AddHostedService<AdbTunnelManager>(provider => provider.GetRequiredService<AdbTunnelManager>());
// A single explicit listener keeps hosting URL overrides from widening the interface.
if (builder.Configuration.GetSection("Kestrel:Endpoints").Exists())
    throw new InvalidOperationException("Custom Kestrel endpoints are disabled.");
int port = builder.Configuration.GetValue("DEVDECK_AGENT_PORT", 8765);
builder.WebHost.ConfigureKestrel(options => { options.Listen(IPAddress.Loopback, port); options.Limits.MaxRequestBodySize = 65536; options.Limits.RequestHeadersTimeout = TimeSpan.FromSeconds(5); });

var token = builder.Configuration["DEVDECK_AGENT_TOKEN"];
if (string.IsNullOrWhiteSpace(token) || token.Length < 32)
    throw new InvalidOperationException("Set DEVDECK_AGENT_TOKEN to a random token of at least 32 characters.");

var expected = SHA256.HashData(Encoding.UTF8.GetBytes("Bearer " + token));
var app = builder.Build();
app.Use(async (context, next) =>
{
    if (context.Request.Headers.Origin.Count != 0 || context.Request.ContentLength > 65536) { context.Response.StatusCode = 403; return; }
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
app.MapGet("/internal/network/interfaces", (WindowsNetworkPolicy policy) => Results.Ok(policy.Snapshot()));
app.MapGet("/internal/capability-registry", (HardwareCapabilityRegistry registry) => Results.Ok(new { version = 1, probing = registry.Probing, capabilities = registry.Snapshot() }));
app.MapPost("/internal/capability-registry/probe", (HardwareCapabilityRegistry registry, IServiceProvider services) => Results.Accepted(value: new { scheduled = registry.RequestProbe(services) }));
app.MapGet("/internal/applications/discover", (WindowsApplicationDiscovery discovery) => Results.Ok(discovery.Discover()));
app.MapGet("/internal/health", () => Results.Ok(new { status = "UP" }));
app.MapGet("/internal/diagnostics", (AgentRuntime runtime) => runtime.Snapshot());
app.MapGet("/internal/adb/devices", async (AdbTunnelManager adb, CancellationToken token) => Results.Ok(await adb.Candidates(token)));
app.MapPost("/internal/adb/register", async (AdbRegistration registration, AdbTunnelManager adb, CancellationToken token) => {
    try { await adb.Register(registration, token); return Results.Ok(adb.Status()); }
    catch (ArgumentException) { return Results.BadRequest(); }
    catch (InvalidOperationException) { return Results.Conflict(new { reason = "Selection or mapping ownership could not be verified" }); }
});
app.MapPost("/internal/adb/disconnect", async (AdbTunnelManager adb, CancellationToken token) => { await adb.Disconnect(token); return Results.Ok(adb.Status()); });
app.MapGet("/internal/adb/status", (AdbTunnelManager adb) => Results.Ok(adb.Status()));
app.MapPost("/internal/shutdown", (IHostApplicationLifetime lifetime) =>
{
    _ = Task.Run(async () => { await Task.Delay(400); lifetime.StopApplication(); });
    return Results.Accepted();
});
app.MapPut("/internal/hardware/sampling", (HardwareDemand.Request request, HardwareDemand demand) =>
{
    if (!Enum.TryParse<HardwareDemand.ResourceMode>(request.Mode, false, out var mode) ||
        !Enum.IsDefined(mode) || mode.ToString() != request.Mode) return Results.BadRequest();
    demand.Renew(mode);
    return Results.Ok(new { mode = mode.ToString(), power = HardwareDemand.Power(), gpuPolicy = demand.Policy.ToString() });
});
Controls.Map(app, minimum);
app.Run();

public partial class Program { }
