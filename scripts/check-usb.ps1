#Requires -Version 7.4
param([string]$AdbPath, [string]$DataRoot)
. "$PSScriptRoot/adb-common.ps1"
$path = Get-DevDeckSelectionPath $DataRoot
if (!(Test-Path -LiteralPath $path)) { Write-Host 'No DEVDECK USB phone has been selected.'; exit 1 }
$selected = Get-Content -LiteralPath $path -Raw | ConvertFrom-Json
$adb = Get-DevDeckAdb $AdbPath
$devices = @(Get-DevDeckCandidates (Invoke-DevDeckAdb $adb @('devices', '-l')))
$device = $devices | Where-Object Serial -eq $selected.serial | Select-Object -First 1
if (!$device -or $device.State -ne 'device') { Write-Host 'Selected USB phone is disconnected, offline, or unauthorized.'; exit 1 }
$mapping = Get-DevDeckReverseMapping $adb $selected.serial $selected.devicePort
if (!$mapping -or $mapping.Remote -ne "tcp:$($selected.hostPort)") { Write-Host 'DEVDECK ADB reverse mapping is not active.'; exit 1 }
Write-Host "Selected phone has a matching reverse mapping. Ownership, TLS identity, controller authentication and exact physical client attribution are separate checks; use Windows tray status."
