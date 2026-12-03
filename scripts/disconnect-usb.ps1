#Requires -Version 7.4
param([string]$AdbPath, [string]$DataRoot)
. "$PSScriptRoot/production-common.ps1"
if ($DataRoot -or (Test-Path -LiteralPath (Join-Path $InstallRoot 'backend/devdeck.jar'))) {
    $DataRoot = Get-ProductionRoot $DataRoot
    $config = Get-ProductionConfig $DataRoot
    $port = $config.agentPort
    $token = (Get-ProductionSecrets $DataRoot).agent
} else {
    $port = if ($env:DEVDECK_AGENT_PORT) { [int]$env:DEVDECK_AGENT_PORT } else { 8765 }
    $token = $env:DEVDECK_AGENT_TOKEN
}
if (!$token -or $token.Length -lt 32) { throw 'Start the authenticated Windows Agent to disable restoration and clean up its owned mapping safely.' }
$result = Invoke-RestMethod "http://127.0.0.1:$port/internal/adb/disconnect" -Method Post -Headers @{Authorization="Bearer $token"} -NoProxy -MaximumRedirection 0 -TimeoutSec 15
Write-Host "USB restoration disabled: $($result.state). Unverified or unreachable mappings are left untouched."
