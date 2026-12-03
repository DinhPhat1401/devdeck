param([Parameter(Mandatory)][string]$PackageRoot)
$ErrorActionPreference='Stop'
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
. "$PackageRoot/scripts/production-common.ps1"
$profile=Join-Path $workspace ('.tools/phase101-runtime-'+[guid]::NewGuid().ToString('N'))
foreach($listener in [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()){if($listener.Port -in @(18880,18865,18844,18843)){throw 'Audit ports occupied; no process was changed.'}}
& "$PackageRoot/scripts/setup.ps1" -Production -DataRoot $profile | Out-Null
$config=Get-ProductionConfig $profile; $config.httpPort=18880;$config.agentPort=18865;$config.usbPort=18844;$config.wifiPort=18843;$config.wifiEnabled=$false
Write-JsonAtomic "$profile/production.json" $config
$secret=Get-ProductionSecrets $profile
$measurements=@();$started=[Diagnostics.Stopwatch]::StartNew()
try {
 & "$PackageRoot/scripts/start.ps1" -DataRoot $profile | Out-Null
 $startupMs=$started.ElapsedMilliseconds
 $run=Get-RunState $profile
 $browser=(Invoke-Local 18880 '/api/v1/local/browser-session' $secret.operator POST).data.token
 $benchmarkFailed=$false
 try { & "$PackageRoot/scripts/benchmark-host.ps1" -DataRoot $profile -Seconds 5 -Samples 1 -OutputPath "$profile/obsolete-benchmark.json" | Out-Null } catch { $benchmarkFailed=$true }
 @{id='RA-101-001';scriptFailed=$benchmarkFailed;reason='Production script uses protected legacy browser secret instead of owner-issued local browser grant';statusSource='See independent benchmark-auth-reproduction.json; this harness captures script failure only';realHardwareWrites=$false}|ConvertTo-Json|Set-Content "$PSScriptRoot/evidence/benchmark-regression.json"
 foreach($mode in @('STANDBY','ECO','ACTIVE','PAUSED')) {
  $null=Invoke-Local 18880 "/api/v1/local/monitor?preference=$mode" $secret.operator POST
  Start-Sleep -Seconds 8
  for($sample=0;$sample -lt 3;$sample++) {
   $before=@{};foreach($name in @('backend','agent','manager')){$process=Get-OwnedProcess $run[$name];if($process){$before[$name]=@{process=$process;cpu=$process.TotalProcessorTime.TotalSeconds}}}
   $clock=[Diagnostics.Stopwatch]::StartNew();Start-Sleep -Seconds 5
   $processes=foreach($name in $before.Keys){$entry=$before[$name];$process=$entry.process;$process.Refresh();$privateWorkingSet=$null;try{$counter=Get-CimInstance Win32_PerfRawData_PerfProc_Process -Filter "IDProcess = $($process.Id)" -ErrorAction Stop;$privateWorkingSet=[long]$counter.WorkingSetPrivate}catch{}
    @{component=$name;cpuPercentOfMachine=100*($process.TotalProcessorTime.TotalSeconds-$entry.cpu)/($clock.Elapsed.TotalSeconds*[Environment]::ProcessorCount);privateBytes=$process.PrivateMemorySize64;workingSetBytes=$process.WorkingSet64;privateWorkingSetBytes=$privateWorkingSet;threads=$process.Threads.Count;handles=$process.HandleCount}}
   $diagnostic=(Invoke-Local 18880 '/api/v1/system/diagnostics' $browser).data
   $measurements+=@{mode=$mode;sample=$sample;sampleSeconds=$clock.Elapsed.TotalSeconds;processes=@($processes);heapUsedBytes=$diagnostic.heapUsedBytes;heapCommittedBytes=$diagnostic.heapCommittedBytes;telemetrySamples=$diagnostic.samples;actualMode=$diagnostic.mode}
  }
 }
 $null=Invoke-Local 18880 '/api/v1/local/monitor?preference=ACTIVE' $secret.operator POST
 $latencies=@();for($i=0;$i -lt 30;$i++){$clock=[Diagnostics.Stopwatch]::StartNew();$null=Invoke-Local 18880 '/api/v1/connection/health' $browser;$latencies+=$clock.Elapsed.TotalMilliseconds}
 $acks=@();for($i=0;$i -lt 20;$i++){$clock=[Diagnostics.Stopwatch]::StartNew();$null=Invoke-Local 18880 '/api/v1/connection/ack' $browser POST;$acks+=$clock.Elapsed.TotalMilliseconds}
 $os=Get-CimInstance Win32_OperatingSystem
 $metrics=(Invoke-Local 18880 '/api/v1/system/metrics' $browser).data
 $reference=@{totalPhysicalBytes=[long]$os.TotalVisibleMemorySize*1024;freePhysicalBytes=[long]$os.FreePhysicalMemory*1024;backendMemory=$metrics.memory;samplingCaveat='Near-time Windows CIM versus cached OSHI; free/available definitions and intervals differ.'}
 @{workload='Production backend/Agent/supervisor, AC state unchanged, no tray, no hardware writes, no selected USB or LAN';startupMs=$startupMs;logicalProcessors=[Environment]::ProcessorCount;observations=$measurements;loopbackHttpRttMs=$latencies;harmlessAckMs=$acks;memoryReference=$reference;physicalUsbWifiRtt=$null;longSoakVerified=$false}|ConvertTo-Json -Depth 8|Set-Content "$PSScriptRoot/evidence/performance.json"
}finally {try{$null=Invoke-Local 18880 '/api/v1/local/monitor?preference=AUTO' $secret.operator POST}catch{};& "$PackageRoot/scripts/stop.ps1" -DataRoot $profile | Out-Null}
Write-Host 'PASS: isolated runtime measurements completed and owned stack stopped.'
