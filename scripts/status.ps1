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
    Write-Host "Enter this bearer token in the dashboard Settings: $($secrets.browser)"
    return
}
$wifiHost = if ($config.wifiAddress.Contains(':')) { '['+$config.wifiAddress+']' } else { $config.wifiAddress }
$lan = if ($config.wifiEnabled) { "https://${wifiHost}:$($config.wifiPort)" } else { 'Disabled' }
if ($PairDevice) {
    if (!$backend) { throw 'DEVDECK backend is not running.' }
    $invite = (Invoke-Local $run.httpPort '/api/v1/local/pair' $secrets.operator 'POST').data
    Write-Host "Pairing code: $($invite.code) (expires $($invite.expiresAt))"
    Write-Host "USB: https://127.0.0.1:$($config.usbPort)   Wi-Fi: $lan"
    Write-Host "Trust via this local SHA-256 fingerprint: $($cert.fingerprint)"
    return
}
$health = 'Unavailable'
$usb = 'Unavailable'
try { if ($backend) { $health = (Invoke-Local $run.httpPort '/api/v1/health' $null).data.status } } catch {}
try { if ($agent) { $usb = (Invoke-Local $run.agentPort '/internal/adb/status' $secrets.agent).state } } catch {}
[pscustomobject]@{ Supervisor=$run.state; Backend=$health; Agent=([bool]$agent); Usb=$usb;
    Dashboard=$(if ($config.web) { "http://127.0.0.1:$($config.httpPort)" } else {'Disabled'});
    Lan=$lan; CertificateExpires=$cert.expires; Logs=(Join-Path $DataRoot 'logs') }
