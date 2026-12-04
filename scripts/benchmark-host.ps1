#Requires -Version 7.4
param([string]$DataRoot,[ValidateRange(5,30)][int]$Seconds=10,[ValidateRange(1,20)][int]$Samples=3,[string]$OutputPath)
. "$PSScriptRoot/production-common.ps1"
$DataRoot=Get-ProductionRoot $DataRoot
$run=Get-RunState $DataRoot
if (!$run -or !(Get-OwnedProcess $run.backend)) { throw 'Start the test host first.' }
$secret=Get-ProductionSecrets $DataRoot
$initial=(Invoke-Local $run.httpPort '/api/v1/local/monitor' $secret.operator).data
$observations=@()
$browserGrant=$null
try {
    foreach($mode in 'STANDBY','ECO','ACTIVE') {
        $null=Invoke-Local $run.httpPort "/api/v1/local/monitor?preference=$mode" $secret.operator POST
        Start-Sleep -Seconds 6
        for($i=0;$i -lt $Samples;$i++) {
            $record=(& "$PSScriptRoot/diagnostics.ps1" -DataRoot $DataRoot -SampleSeconds $Seconds) | ConvertFrom-Json
            # Renew only the bounded loopback grant; never use the legacy static browser secret.
            if (!$browserGrant -or [DateTimeOffset]::UtcNow.AddSeconds(5) -ge [DateTimeOffset]::Parse($browserGrant.expiresAt)) {
                $browserGrant=(Invoke-Local $run.httpPort '/api/v1/local/browser-session' $secret.operator POST).data
                if (!$browserGrant.token -or [DateTimeOffset]::Parse($browserGrant.expiresAt) -le [DateTimeOffset]::UtcNow) {
                    throw 'A valid short-lived loopback diagnostics grant was not issued.'
                }
            }
            $system=(Invoke-Local $run.httpPort '/api/v1/system/diagnostics' $browserGrant.token).data
            $pidMetrics=foreach($name in 'backend','agent') {
                $proc=Get-OwnedProcess $run[$name]
                if($proc) {
                    @{component=$name; threads=$proc.Threads.Count; pid=$proc.Id; uptimeSeconds=[Math]::Round(
                        ([DateTime]::UtcNow-$proc.StartTime.ToUniversalTime()).TotalSeconds,1)}
                }
            }
            $observations += [pscustomobject]@{mode=$mode; backend=$record.backend; agent=$record.agent;
                javaHeapUsedBytes=$system.heapUsedBytes; javaHeapCommittedBytes=$system.heapCommittedBytes;
                garbageCollections=$system.garbageCollections; samples=$system.samples;
                power=$system.agent.power; processes=@($pidMetrics)}
        }
    }
}
finally { $null=Invoke-Local $run.httpPort ("/api/v1/local/monitor?preference="+$initial.preference) $secret.operator POST }
$result=@{version=1;sampleSeconds=$Seconds;samplesPerMode=$Samples;workload='Forced monitoring modes, no synthetic hardware commands';observations=$observations}
if ($OutputPath) { Write-JsonAtomic ([IO.Path]::GetFullPath($OutputPath)) $result }
else { $result | ConvertTo-Json -Depth 8 }
