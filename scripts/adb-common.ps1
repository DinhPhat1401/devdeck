#Requires -Version 7.4
$ErrorActionPreference = 'Stop'

function Get-DevDeckAdb([string]$RequestedPath) {
    if ($RequestedPath) {
        if (!(Test-Path -LiteralPath $RequestedPath -PathType Leaf)) { throw 'The supplied adb.exe path does not exist.' }
        return (Resolve-Path -LiteralPath $RequestedPath).Path
    }
    $command = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }
    $sdk = $env:ANDROID_HOME
    if (!$sdk) { $sdk = $env:ANDROID_SDK_ROOT }
    if (!$sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
    $candidate = Join-Path $sdk 'platform-tools\adb.exe'
    if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
    throw 'Android adb.exe was not found. Install Android SDK Platform Tools.'
}

function Invoke-DevDeckAdb([string]$Adb, [string[]]$Arguments) {
    $previous = $env:ADB_SERVER_SOCKET
    $previousAddress = $env:ANDROID_ADB_SERVER_ADDRESS
    $previousPort = $env:ANDROID_ADB_SERVER_PORT
    try {
        Remove-Item Env:ADB_SERVER_SOCKET,Env:ANDROID_ADB_SERVER_ADDRESS,Env:ANDROID_ADB_SERVER_PORT -ErrorAction SilentlyContinue
        $listeners = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
        if ($listeners | Where-Object { $_.Port -eq 5037 -and ![Net.IPAddress]::IsLoopback($_.Address) }) {
            throw "ADB server listener is not loopback-only."
        }
        $lines = & $Adb @Arguments 2>&1
    } finally {
        $env:ADB_SERVER_SOCKET = $previous
        $env:ANDROID_ADB_SERVER_ADDRESS = $previousAddress
        $env:ANDROID_ADB_SERVER_PORT = $previousPort
    }
    if ($LASTEXITCODE -ne 0) { throw 'ADB command failed. Check the Android SDK Platform Tools and USB debugging state.' }
    return ($lines -join [Environment]::NewLine)
}

function Get-DevDeckCandidates([string]$Output) {
    foreach ($line in ($Output -split "`r?`n")) {
        $parts = @($line -split '\s+' | Where-Object { $_ })
        if ($parts.Count -lt 2 -or $parts[0] -eq 'List' -or $parts[0].StartsWith('*')) { continue }
        $serial = $parts[0]
        $state = $parts[1]
        if ($serial.StartsWith('emulator-', [StringComparison]::OrdinalIgnoreCase) -or $serial.Contains(':')) { continue }
        $ip = $null
        if ([Net.IPAddress]::TryParse($serial, [ref]$ip)) { continue }
        $model = ($parts | Where-Object { $_.StartsWith('model:') } | Select-Object -First 1) -replace '^model:', ''
        [pscustomobject]@{ Serial = $serial; State = $state; Model = $model }
    }
}

function Get-DevDeckReverseMapping([string]$Adb, [string]$Serial, [int]$DevicePort) {
    $output = Invoke-DevDeckAdb $Adb @('-s', $Serial, 'reverse', '--list')
    foreach ($line in ($output -split "`r?`n")) {
        $parts = @($line -split '\s+' | Where-Object { $_ })
        if ($parts.Count -ge 3 -and $parts[0] -eq $Serial) { $parts = $parts[1..($parts.Count - 1)] }
        if ($parts.Count -ge 2 -and $parts[0] -eq "tcp:$DevicePort") {
            return [pscustomobject]@{ Local = $parts[0]; Remote = $parts[1] }
        }
    }
    return $null
}

function Get-DevDeckSelectionPath([string]$DataRoot) {
    if ($DataRoot) { return (Join-Path ([IO.Path]::GetFullPath($DataRoot)) "adb-device.json") }
    $folder = Join-Path $env:LOCALAPPDATA 'DEVDECK'
    if (!(Test-Path -LiteralPath $folder)) { New-Item -ItemType Directory -Path $folder | Out-Null }
    return (Join-Path $folder 'adb-device.json')
}

function Write-DevDeckSelection([string]$Path, [object]$Selection) {
    $temporary = "$Path.tmp"
    [IO.File]::WriteAllText($temporary, ($Selection | ConvertTo-Json -Compress), [Text.UTF8Encoding]::new($false))
    if (Test-Path -LiteralPath $Path) { [IO.File]::Replace($temporary, $Path, $null) }
    else { [IO.File]::Move($temporary, $Path) }
}
