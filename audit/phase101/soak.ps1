param([Parameter(Mandatory)][string]$PackageRoot)
$ErrorActionPreference='Stop'
. "$PackageRoot/scripts/production-common.ps1"
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$profile=Join-Path $workspace ('.tools/phase101-soak-'+[guid]::NewGuid().ToString('N'))
foreach($listener in [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()){if($listener.Port -in @(18880,18865,18844,18843)){throw 'Audit ports occupied'}}
$baseline=@();for($i=0;$i -lt 3;$i++){$cpu=Get-CimInstance Win32_PerfFormattedData_PerfOS_Processor -Filter "Name='_Total'";$os=Get-CimInstance Win32_OperatingSystem;$baseline+=@{cpuPercent=$cpu.PercentProcessorTime;freePhysicalBytes=[long]$os.FreePhysicalMemory*1024};Start-Sleep -Seconds 1}
& "$PackageRoot/scripts/setup.ps1" -Production -DataRoot $profile|Out-Null
$config=Get-ProductionConfig $profile;$config.httpPort=18880;$config.agentPort=18865;$config.usbPort=18844;$config.wifiPort=18843;$config.wifiEnabled=$false;Write-JsonAtomic "$profile/production.json" $config
$secret=Get-ProductionSecrets $profile;$rows=@();$clock=[Diagnostics.Stopwatch]::new()
try {
 & "$PackageRoot/scripts/start.ps1" -DataRoot $profile|Out-Null
 $browser=(Invoke-Local 18880 '/api/v1/local/browser-session' $secret.operator POST).data.token
 $run=Get-RunState $profile;$null=Invoke-Local 18880 '/api/v1/local/monitor?preference=ECO' $secret.operator POST
 Start-Sleep -Seconds 8;$clock.Start()
 while($clock.Elapsed.TotalSeconds -lt 180){$values=foreach($name in @('backend','agent','manager')){$process=Get-OwnedProcess $run[$name];if($process){$process.Refresh();@{component=$name;privateBytes=$process.PrivateMemorySize64;workingSetBytes=$process.WorkingSet64;handles=$process.HandleCount;threads=$process.Threads.Count}}};$d=(Invoke-Local 18880 '/api/v1/system/diagnostics' $browser).data;$rows+=@{atSeconds=$clock.Elapsed.TotalSeconds;processes=@($values);heapUsedBytes=$d.heapUsedBytes;heapCommittedBytes=$d.heapCommittedBytes;telemetrySamples=$d.samples};Start-Sleep -Seconds 5}
 @{durationSeconds=$clock.Elapsed.TotalSeconds;mode='ECO';sampleCount=$rows.Count;baselineScope='Isolated Host not started; unrelated desktop workload not controlled; not a claim no other developer process exists';baseline=$baseline;observations=$rows;trayIncluded=$false;gpuResidencyVerified=$false;longDurationStabilityVerified=$false}|ConvertTo-Json -Depth 8|Set-Content "$PSScriptRoot/evidence/soak.json"
}finally{& "$PackageRoot/scripts/stop.ps1" -DataRoot $profile|Out-Null}
'Short ECO soak completed; owned stack stopped.'
