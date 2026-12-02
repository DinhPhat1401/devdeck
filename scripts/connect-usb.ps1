#Requires -Version 7.4
param([int]$DevicePort=10000,[int]$HostPort=10000,[string]$AdbPath,[string]$Serial,[string]$DataRoot)
. "$PSScriptRoot/adb-common.ps1"
if ($DataRoot -or (Test-Path -LiteralPath (Join-Path $PSScriptRoot '../backend/devdeck.jar'))) {
    . "$PSScriptRoot/production-common.ps1"
    $DataRoot = Get-ProductionRoot $DataRoot
    $config = Get-ProductionConfig $DataRoot
    $DevicePort = $config.usbPort
    $HostPort = $config.usbPort
    if (!$AdbPath) { $AdbPath = $config.adbPath }
}
foreach ($port in $DevicePort,$HostPort) { if ($port -lt 1 -or $port -gt 65535) { throw 'USB ports must be between 1 and 65535.' } }
$adb = Get-DevDeckAdb $AdbPath
$candidates = @(Get-DevDeckCandidates (Invoke-DevDeckAdb $adb @('devices','-l')))
$authorized = @($candidates | Where-Object State -eq 'device')
if (!$authorized.Count) {
    if ($candidates | Where-Object State -eq 'unauthorized') { throw 'Unlock the phone and approve USB debugging.' }
    throw 'No authorized Android device is connected by USB.'
}
if ($Serial) {
    $device = $authorized | Where-Object Serial -ceq $Serial | Select-Object -First 1
    if (!$device) { throw 'The explicitly selected serial is not an authorized physical USB device.' }
} else {
    for ($i=0; $i -lt $authorized.Count; $i++) { Write-Host ('[{0}] {1}' -f ($i+1), $authorized[$i].Model) }
    $selectedIndex = 0
    $selection = Read-Host 'Choose the phone number'
    if (![int]::TryParse($selection,[ref]$selectedIndex) -or $selectedIndex -lt 1 -or $selectedIndex -gt $authorized.Count) {
        throw 'No valid device was selected.'
    }
    $device = $authorized[$selectedIndex-1]
}
$path = Get-DevDeckSelectionPath $DataRoot
$previous = if (Test-Path -LiteralPath $path) { Get-Content -LiteralPath $path -Raw | ConvertFrom-Json }
if ($previous -and ($previous.serial -cne $device.Serial -or $previous.devicePort -ne $DevicePort -or $previous.hostPort -ne $HostPort)) {
    throw 'Disconnect the previous DEVDECK selection before replacing it.'
}
$mapping = Get-DevDeckReverseMapping $adb $device.Serial $DevicePort
if ($mapping -and (!$previous.mappingOwned -or $mapping.Remote -ne "tcp:$HostPort")) {
    throw 'An existing reverse mapping is not owned by this DEVDECK profile.'
}
if (!$mapping) {
    Invoke-DevDeckAdb $adb @('-s',$device.Serial,'reverse','--no-rebind',"tcp:$DevicePort","tcp:$HostPort") | Out-Null
}
$verified = Get-DevDeckReverseMapping $adb $device.Serial $DevicePort
if (!$verified -or $verified.Remote -ne "tcp:$HostPort") { throw 'ADB did not confirm the reverse mapping.' }
Write-DevDeckSelection $path ([pscustomobject]@{serial=$device.Serial; devicePort=$DevicePort; hostPort=$HostPort;
    mappingOwned=$true; selectedAt=[DateTimeOffset]::UtcNow.ToString('O')})
Write-Host "USB mapping verified for $($device.Model): tcp:$DevicePort to Windows tcp:$HostPort."
