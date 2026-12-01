#Requires -Version 7.4
param([string]$DataRoot,[string]$OutputPath,[ValidateRange(1,30)][int]$SampleSeconds=2)
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
$run = Get-RunState $DataRoot
$result = [ordered]@{version=1; sampledAt=[DateTimeOffset]::UtcNow.ToString('O'); backend=$null; agent=$null; usb=$null; events=@()}
if ($run) {
    $secrets = Get-ProductionSecrets $DataRoot
    $tracked = @{}
    foreach ($name in 'backend','agent') {
        $proc = Get-OwnedProcess $run[$name]
        if ($proc) { $tracked[$name] = @{process=$proc; cpu=$proc.TotalProcessorTime.TotalSeconds} }
    }
    if ($tracked.Count) {
        $timer = [Diagnostics.Stopwatch]::StartNew()
        Start-Sleep -Seconds $SampleSeconds
        foreach ($name in $tracked.Keys) {
            $entry = $tracked[$name]
            $process = $entry.process
            $process.Refresh()
            if (!$process.HasExited) {
                $result[$name] = @{workingSetBytes=$process.WorkingSet64; privateBytes=$process.PrivateMemorySize64
                    cpuPercentOfMachine=[Math]::Round(100*($process.TotalProcessorTime.TotalSeconds-$entry.cpu)/
                        ($timer.Elapsed.TotalSeconds*[Environment]::ProcessorCount),2)}
            }
        }
    }
    try {
        $usb = Invoke-Local $run.agentPort '/internal/adb/status' $secrets.agent
        $result.usb = @{state=$usb.state; available=$usb.available}
    } catch {}
}
$log = Join-Path $DataRoot 'logs/startup.jsonl'
if (Test-Path -LiteralPath $log) {
    $result.events = @(Get-Content -LiteralPath $log -Tail 60 | ForEach-Object {
        try {
            $entry = $_ | ConvertFrom-Json
            if ($entry.event -in @('agent.health','backend.health','adb.status','supervisor.failure','supervisor.stop') -and
                $entry.result -in @('ready','failure','clean','see-component-logs','NotConfigured','Connected','AdbUnavailable',
                    'InvalidSelection','Unauthorized','Disconnected','Offline','PortConflict','MappingFailed','Error')) {
                @{timestamp=([DateTimeOffset]::Parse($entry.timestamp).ToString('O'));event=$entry.event;result=$entry.result}
            }
        } catch {}
    })
}
if ($OutputPath) { Write-JsonAtomic ([IO.Path]::GetFullPath($OutputPath)) $result }
else { $result | ConvertTo-Json -Depth 6 }
