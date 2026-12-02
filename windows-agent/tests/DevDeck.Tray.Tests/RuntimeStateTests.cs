using System.Diagnostics;
using System.Text.Json;
using Xunit;

public class RuntimeStateTests
{
    private static JsonDocument State(DateTimeOffset stamp) => JsonDocument.Parse(JsonSerializer.Serialize(new {
        state = "running", updatedAt = stamp, authenticatedTransport = "USB", resourceMode = "ACTIVE",
        manager = new { pid = 1, session = 1, started = "123", path = "manager.exe" },
        backend = new { pid = 2, session = 1, started = "124", path = "java.exe" },
        agent = new { pid = 3, session = 1, started = "125", path = "dotnet.exe" }
    }));

    [Fact] public void LiveRecentStackCanReportConnected()
    {
        var now = DateTimeOffset.UtcNow;
        using var state = State(now);
        Assert.Equal("Connected through USB", RuntimeState.Evaluate(state.RootElement, now, _ => true));
    }

    [Theory] [InlineData(31)] [InlineData(-6)]
    public void OldOrFutureStateCannotClaimRunning(int seconds)
    {
        var now = DateTimeOffset.UtcNow;
        using var state = State(now.AddSeconds(-seconds));
        Assert.Equal("Status unavailable", RuntimeState.Evaluate(state.RootElement, now, _ => true));
    }

    [Fact] public void DeadSupervisorAndPartialFailureAreNotConnected()
    {
        var now = DateTimeOffset.UtcNow;
        using var state = State(now);
        Assert.Equal("Status unavailable", RuntimeState.Evaluate(state.RootElement, now, p => p.Pid != 1));
        Assert.Equal("Degraded", RuntimeState.Evaluate(state.RootElement, now, p => p.Pid != 3));
    }

    [Fact] public void ProcessIdentityRejectsPidReuseWrongSessionAndWrongPath()
    {
        using var process = Process.GetCurrentProcess();
        var record = new OwnedProcess(process.Id, process.SessionId, process.StartTime.ToUniversalTime().Ticks.ToString(), process.MainModule!.FileName);
        Assert.True(RuntimeState.IsAlive(record));
        Assert.False(RuntimeState.IsAlive(record with { Started = "0" }));
        Assert.False(RuntimeState.IsAlive(record with { Session = record.Session + 1 }));
        Assert.False(RuntimeState.IsAlive(record with { Path = "unrelated.exe" }));
    }
}
