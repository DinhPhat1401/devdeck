#Requires -Version 7.4
param([Parameter(Mandatory)][string]$PackageRoot,[Parameter(Mandatory)][string]$DataRoot)
$ErrorActionPreference='Stop'
. "$PackageRoot/scripts/production-common.ps1"
$secrets=Get-ProductionSecrets $DataRoot
$config=Get-ProductionConfig $DataRoot
function Wait-SelectedTunnel {
    for ($i=0;$i -lt 30;$i++) {
        if ((Invoke-Local $config.agentPort '/internal/adb/status' $secrets.agent).available) { return }
        Start-Sleep -Milliseconds 300
    }
    throw 'The explicitly registered physical USB tunnel was not restored.'
}
$started=$false
try {
    & "$PackageRoot/scripts/start.ps1" -DataRoot $DataRoot | Out-Null
    $started=$true
    Wait-SelectedTunnel
    $testRequest=@{dataRoot=$DataRoot;ownerToken=$secrets.operator}|ConvertTo-Json -Compress
    $testRequest | & node.exe "$PSScriptRoot/phase92-host-smoke.mjs"
    if ($LASTEXITCODE -ne 0) { throw 'Harmless production protocol smoke failed.' }
    & "$PackageRoot/scripts/restart.ps1" -DataRoot $DataRoot | Out-Null
    Wait-SelectedTunnel
    $config=Get-ProductionConfig $DataRoot
    if ((Invoke-Local $config.httpPort '/api/v1/health' '').data.status -ne 'UP') { throw 'Restarted backend did not become healthy.' }
    $reply=Invoke-WebRequest "http://127.0.0.1:$($config.httpPort)/" -NoProxy -MaximumRedirection 0 -TimeoutSec 5
    if ($reply.StatusCode -ne 200 -or $reply.Content -notmatch 'assets/') { throw 'Packaged web assets were not served.' }
    'PASS: packaged start, approved USB restore, TLS/pairing/SSE/revoke, restart and bundled browser assets.'
} finally {
    if ($started) { & "$PackageRoot/scripts/stop.ps1" -DataRoot $DataRoot | Out-Null }
}
