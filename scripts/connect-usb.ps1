#Requires -Version 7.4
param(
    [int]$DevicePort = 8080,
    [int]$HostPort = 8080,
    [string]$AdbPath
)
. "$PSScriptRoot/adb-common.ps1"
foreach ($port in $DevicePort, $HostPort) { if ($port -lt 1 -or $port -gt 65535) { throw 'Ports must be between 1 and 65535.' } }
$adb = Get-DevDeckAdb $AdbPath
$devicesOutput = Invoke-DevDeckAdb $adb @('devices', '-l')
$candidates = @(Get-DevDeckCandidates $devicesOutput)
$authorized = @($candidates | Where-Object State -eq 'device')
if (!$authorized.Count) {
    if ($candidates | Where-Object State -eq 'unauthorized') { throw 'Android reports an unauthorized USB device. Unlock the phone and approve USB debugging.' }
    throw 'No selectable USB Android device is connected. A charging cable alone does not provide an ADB data connection.'
}
Write-Host 'Authorized USB candidates:'
for ($index = 0; $index -lt $authorized.Count; $index++) {
    $entry = $authorized[$index]
    Write-Host ("[{0}] {1}  {2}" -f ($index + 1), $entry.Model, $entry.Serial)
}
$selection = Read-Host 'Choose one phone number to explicitly select'
$selectedIndex = 0
if (!( [int]::TryParse($selection, [ref]$selectedIndex)) -or $selectedIndex -lt 1 -or $selectedIndex -gt $authorized.Count) {
    throw 'No valid device was selected.'
}
$device = $authorized[$selectedIndex - 1]
$mapping = Get-DevDeckReverseMapping $adb $device.Serial $DevicePort
if ($mapping -and $mapping.Remote -ne "tcp:$HostPort") {
    throw 'The DEVDECK device port is already owned by a different reverse mapping; it was left unchanged.'
}
if (!$mapping) { Invoke-DevDeckAdb $adb @('-s', $device.Serial, 'reverse', "tcp:$DevicePort", "tcp:$HostPort") | Out-Null }
$verified = Get-DevDeckReverseMapping $adb $device.Serial $DevicePort
if (!$verified -or $verified.Remote -ne "tcp:$HostPort") { throw 'ADB did not confirm the requested reverse mapping.' }
$path = Get-DevDeckSelectionPath
Write-DevDeckSelection $path ([pscustomobject]@{
    serial = $device.Serial
    devicePort = $DevicePort
    hostPort = $HostPort
    mappingOwned = $true
    selectedAt = [DateTimeOffset]::UtcNow.ToString('O')
})
Write-Host "DEVDECK USB mapping verified for $($device.Model): device tcp:$DevicePort → Windows tcp:$HostPort."
Write-Host 'The Windows Agent will restore this mapping after ADB or USB reconnects.'
