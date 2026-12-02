using System.Diagnostics;

public sealed class AgentRuntime
{
    private readonly object _gate = new();
    private long _lastTime;
    private TimeSpan _lastCpu;
    private static readonly long StartedAt = Stopwatch.GetTimestamp();

    public object Snapshot()
    {
        lock (_gate)
        {
            using var process = Process.GetCurrentProcess();
            var now = Stopwatch.GetTimestamp();
            var cpu = process.TotalProcessorTime;
            var elapsed = _lastTime == 0 ? 0 : Stopwatch.GetElapsedTime(_lastTime, now).TotalSeconds;
            double? load = elapsed > 0 ? 100 * (cpu - _lastCpu).TotalSeconds / (elapsed * Environment.ProcessorCount) : null;
            _lastCpu = cpu;
            _lastTime = now;
            return new { pid = process.Id, cpuPercentOfMachine = load, workingSetBytes = process.WorkingSet64,
                privateBytes = process.PrivateMemorySize64, threads = process.Threads.Count,
                uptimeMs = (long)Stopwatch.GetElapsedTime(StartedAt, now).TotalMilliseconds };
        }
    }
}
