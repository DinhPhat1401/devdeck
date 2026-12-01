#Requires -Version 7.4
param([string]$AdbPath, [string]$DataRoot)
. "$PSScriptRoot/adb-common.ps1"
$path = Get-DevDeckSelectionPath $DataRoot
if (!(Test-Path -LiteralPath $path)) { Write-Host 'No DEVDECK USB mapping is selected.'; return }
$selected = Get-Content -LiteralPath $path -Raw | ConvertFrom-Json
if ($selected.mappingOwned -eq $true) {
    $adb = Get-DevDeckAdb $AdbPath
    $mapping = Get-DevDeckReverseMapping $adb $selected.serial $selected.devicePort
    if ($mapping -and $mapping.Remote -eq "tcp:$($selected.hostPort)") {
        Invoke-DevDeckAdb $adb @('-s', [string]$selected.serial, 'reverse', '--remove', "tcp:$($selected.devicePort)") | Out-Null
        Write-Host "Removed the DEVDECK-owned reverse mapping tcp:$($selected.devicePort)."
    } elseif ($mapping) {
        Write-Host 'The reverse mapping changed and was left untouched.'
    }
}
Remove-Item -LiteralPath $path -Force
Write-Host 'DEVDECK USB selection cleared.'
