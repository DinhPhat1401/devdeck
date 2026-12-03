#Requires -Version 7.4
param([string]$DataRoot, [switch]$PairDevice, [switch]$ShowBrowserToken)
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
$config = Get-ProductionConfig $DataRoot
$run = Get-RunState $DataRoot
$backend = if ($run) { Get-OwnedProcess $run.backend }
$agent = if ($run) { Get-OwnedProcess $run.agent }
if (!$backend -and !$agent) { Write-Host 'DEVDECK is stopped.'; return }
$secrets = Get-ProductionSecrets $DataRoot
$cert = Get-Content -LiteralPath (Join-Path $DataRoot 'certificate.json') -Raw | ConvertFrom-Json
if ($ShowBrowserToken) {
    if (!$config.web) { throw 'The browser dashboard is disabled.' }
    $session = (Invoke-Local $config.httpPort "/api/v1/local/browser-session" $secrets.operator "POST").data
    Write-Host "Enter this local-only access token in dashboard Settings (expires $($session.expiresAt)): $($session.token)"
    return
}
$lan = 'Disabled or unavailable'
try {
    if ($backend) {
        $actual = (Invoke-Local $config.httpPort '/api/v1/local/lan' $secrets.operator).data.status
        if ($actual.enabled) { $lan = "https://$($actual.hostname):$($actual.port)" }
    }
} catch {}
if ($PairDevice) { throw 'Open Pair Android Device from the DEVDECK Windows tray. Pairing now requires QR trust provisioning and explicit local approval.' }
$health = 'Unavailable'
$usb = 'Unavailable'
try { if ($backend) { $health = (Invoke-Local $run.httpPort '/api/v1/health' $null).data.status } } catch {}
try { if ($agent) { $usb = (Invoke-Local $run.agentPort '/internal/adb/status' $secrets.agent).state } } catch {}
[pscustomobject]@{ Supervisor=$run.state; Backend=$health; Agent=([bool]$agent); Usb=$usb;
    Dashboard=$(if ($config.web) { "http://127.0.0.1:$($config.httpPort)" } else {'Disabled'});
    Lan=$lan; CertificateExpires=$cert.expires; Logs=(Join-Path $DataRoot 'logs') }
