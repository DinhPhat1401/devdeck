#Requires -Version 7.4
$ErrorActionPreference = 'Stop'
$InstallRoot = Split-Path $PSScriptRoot -Parent

function Get-ProductionRoot([string]$Path) {
    if (!$Path) { $Path = Join-Path $env:LOCALAPPDATA 'DEVDECK/production' }
    return [IO.Path]::GetFullPath($Path)
}

function Write-JsonAtomic([string]$Path, [object]$Value) {
    $temporary = "$Path.$([guid]::NewGuid().ToString('N')).tmp"
    try {
        [IO.File]::WriteAllText($temporary, ($Value | ConvertTo-Json -Depth 12), [Text.UTF8Encoding]::new($false))
        [IO.File]::Move($temporary, $Path, $true)
    } finally {
        if ([IO.File]::Exists($temporary)) { [IO.File]::Delete($temporary) }
    }
}

function New-RandomSecret {
    return [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
}
function Protect-LocalSecret([string]$Value) {
    ConvertTo-SecureString -String $Value -AsPlainText -Force | ConvertFrom-SecureString
}
function Unprotect-LocalSecret([string]$Value) {
    return [Net.NetworkCredential]::new('', (ConvertTo-SecureString $Value)).Password
}

function Get-ProductionConfig([string]$DataRoot) {
    if ((Get-Item -LiteralPath (Join-Path $DataRoot "production.json")).Length -gt 65536) { throw "Production configuration exceeds size limit." }
    $config = Get-Content -LiteralPath (Join-Path $DataRoot 'production.json') -Raw | ConvertFrom-Json -AsHashtable
    if ($config.version -notin @(1,2) -or $config.web -isnot [bool] -or $config.wifiEnabled -isnot [bool] -or $config.wifiAddress -isnot [string]) {
        throw 'Invalid production configuration. Run setup.ps1 -Production.'
    }
    $ports = @($config.httpPort, $config.agentPort, $config.usbPort, $config.wifiPort)
    if (@($ports | Sort-Object -Unique).Count -ne 4) { throw 'Production listener ports must be unique.' }
    foreach ($port in $ports) {
        if (($port -isnot [int] -and $port -isnot [long]) -or $port -lt 1024 -or $port -gt 65535 -or $port -eq 5037) {
            throw 'Invalid production listener port.'
        }
    }
    # Legacy fixed-address Wi-Fi fields are retained for config compatibility only.
    # LAN admission is now an explicit private-adapter policy owned by the backend.
    if ($config.adbPath -and (![IO.Path]::IsPathFullyQualified($config.adbPath) -or !(Test-Path -LiteralPath $config.adbPath -PathType Leaf))) {
        throw 'Invalid adbPath. Configure the absolute SDK Platform Tools path.'
    }
    return $config
}

function Get-ProductionSecrets([string]$DataRoot) {
    $stored = Get-Content -LiteralPath (Join-Path $DataRoot 'secrets.dpapi.json') -Raw | ConvertFrom-Json -AsHashtable
    $secrets = @{}
    foreach ($name in 'agent','operator','browser','tls') {
        if (!$stored[$name]) { throw 'Run setup.ps1 -Production as the interactive user.' }
        $secrets[$name] = Unprotect-LocalSecret $stored[$name]
    }
    return $secrets
}

function Get-RunState([string]$DataRoot) {
    $path = Join-Path $DataRoot 'runtime.json'
    if (Test-Path -LiteralPath $path) { Get-Content -LiteralPath $path -Raw | ConvertFrom-Json -AsHashtable }
}

function Get-OwnedProcess($Record) {
    if (!$Record -or !$Record.pid) { return }
    $process = Get-Process -Id $Record.pid -ErrorAction SilentlyContinue
    if ($process -and $process.SessionId -eq $Record.session -and
        $process.StartTime.ToUniversalTime().Ticks.ToString() -eq $Record.started -and
        $process.Path -eq $Record.path) { return $process }
}

function Get-ProcessRecord($Process) {
    return @{pid=$Process.Id; session=$Process.SessionId; started=$Process.StartTime.ToUniversalTime().Ticks.ToString(); path=$Process.Path}
}

function Invoke-Local([int]$Port, [string]$Path, [string]$Token, [string]$Method = 'GET') {
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    Invoke-RestMethod "http://127.0.0.1:$Port$Path" -Method $Method -Headers $headers -NoProxy -MaximumRedirection 0 -TimeoutSec 3
}

function Write-ProductionEvent([string]$DataRoot, [string]$Event, [string]$Result) {
    $folder = Join-Path $DataRoot 'logs'
    New-Item -ItemType Directory -Force -Path $folder | Out-Null
    $file = Join-Path $folder 'startup.jsonl'
    if ((Test-Path -LiteralPath $file) -and (Get-Item -LiteralPath $file).Length -gt 1MB) {
        [IO.File]::Move($file, "$file.1", $true)
    }
    @{timestamp=[DateTimeOffset]::UtcNow.ToString('O'); event=$Event; result=$Result} | ConvertTo-Json -Compress | Add-Content -LiteralPath $file
}

function Update-ProductionSchema([string]$DataRoot) {
    $config=Get-ProductionConfig $DataRoot
    if ($config.version -eq 2) { return }
    $source=Join-Path $DataRoot 'production.json'
    $backupRoot=Join-Path $DataRoot 'backups'
    New-Item -ItemType Directory -Path $backupRoot -Force | Out-Null
    $backup=Join-Path $backupRoot ('production-v1-' + [guid]::NewGuid().ToString('N') + '.json')
    Copy-Item -LiteralPath $source -Destination $backup -ErrorAction Stop
    # Version 2 changes the managed schema boundary, not identity, credentials or user definitions.
    $config.version=2
    Write-JsonAtomic $source $config
}
