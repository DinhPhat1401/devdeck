#Requires -Version 7.4
param([int]$DevicePort=8444,[int]$HostPort=8444,[string]$AdbPath,[string]$Serial,[string]$DataRoot)
. "$PSScriptRoot/production-common.ps1"
if ($DataRoot -or (Test-Path -LiteralPath (Join-Path $InstallRoot 'backend/devdeck.jar'))) {
    $DataRoot = Get-ProductionRoot $DataRoot
    $config = Get-ProductionConfig $DataRoot
    $DevicePort = $HostPort = $config.usbPort
    $port = $config.agentPort
    $token = (Get-ProductionSecrets $DataRoot).agent
} else {
    $port = if ($env:DEVDECK_AGENT_PORT) { [int]$env:DEVDECK_AGENT_PORT } else { 8765 }
    $token = $env:DEVDECK_AGENT_TOKEN
}
if (!$token -or $token.Length -lt 32) { throw 'Start the authenticated Windows Agent first; configure DEVDECK_AGENT_TOKEN for development.' }
if ($AdbPath) { Write-Host 'The runtime Agent owns ADB. Configure its DEVDECK_ADB_PATH before startup; this script never starts another mapping manager.' }
$candidates = @(Invoke-Local $port '/internal/adb/devices' $token)
$authorized = @($candidates | Where-Object State -eq 'device')
if (!$authorized.Count) { throw 'No verified authorized physical USB device. Unlock the phone, authorize USB debugging and retry.' }
if ($Serial) {
    $device = @($authorized | Where-Object Serial -CEQ $Serial)
    if ($device.Count -ne 1) { throw 'Explicit selection does not match a verified USB device.' }
    $device = $device[0]
} else {
    if (![Environment]::UserInteractive) { throw 'Initial registration needs an explicit device choice. Use the Windows tray or pass -Serial.' }
    for ($i=0; $i -lt $authorized.Count; $i++) { Write-Host ('[{0}] {1}' -f ($i+1), $authorized[$i].Model) }
    $choice = 0
    if (![int]::TryParse((Read-Host 'Choose the physical USB phone to approve'), [ref]$choice) -or $choice -lt 1 -or $choice -gt $authorized.Count) { throw 'No device approved.' }
    $device = $authorized[$choice-1]
}
$body = @{serial=$device.Serial; devicePort=$DevicePort; hostPort=$HostPort} | ConvertTo-Json -Compress
$result = Invoke-RestMethod "http://127.0.0.1:$port/internal/adb/register" -Method Post -Headers @{Authorization="Bearer $token"} -ContentType 'application/json' -Body $body -NoProxy -MaximumRedirection 0 -TimeoutSec 20
Write-Host "USB registration state: $($result.state). Backend identity and controller authentication are verified separately."
