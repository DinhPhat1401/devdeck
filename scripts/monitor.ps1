#Requires -Version 7.4
param([string]$DataRoot, [ValidateSet("AUTO","ACTIVE","ECO","STANDBY","PAUSED")][string]$Mode)
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
$run = Get-RunState $DataRoot
if (!$run -or !(Get-OwnedProcess $run.backend)) { throw "DEVDECK is not running." }
$secret = Get-ProductionSecrets $DataRoot
$method = if ($Mode) { "POST" } else { "GET" }
$path = if ($Mode) { "/api/v1/local/monitor?preference=$Mode" } else { "/api/v1/local/monitor" }
(Invoke-Local $run.httpPort $path $secret.operator $method).data
