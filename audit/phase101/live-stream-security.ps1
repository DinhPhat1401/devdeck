param([Parameter(Mandatory)][string]$PackageRoot)
$ErrorActionPreference='Stop'
. "$PackageRoot/scripts/production-common.ps1"
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$profile=Join-Path $workspace ('.tools/phase101-streams-'+[guid]::NewGuid().ToString('N'))
foreach($listener in [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()){if($listener.Port -in @(18880,18865,18844,18843)){throw 'Audit ports occupied'}}
& "$PackageRoot/scripts/setup.ps1" -Production -DataRoot $profile|Out-Null
$config=Get-ProductionConfig $profile;$config.httpPort=18880;$config.agentPort=18865;$config.usbPort=18844;$config.wifiPort=18843;$config.wifiEnabled=$false;Write-JsonAtomic "$profile/production.json" $config
$secret=Get-ProductionSecrets $profile
try{& "$PackageRoot/scripts/start.ps1" -DataRoot $profile|Out-Null;@{dataRoot=$profile;ownerToken=$secret.operator}|ConvertTo-Json -Compress|node "$PSScriptRoot/live-stream-security.mjs";if($LASTEXITCODE -ne 0){throw 'Independent stream security assertions failed'}}finally{& "$PackageRoot/scripts/stop.ps1" -DataRoot $profile|Out-Null}
