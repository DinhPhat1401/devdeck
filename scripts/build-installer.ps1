#Requires -Version 7.4
param([Parameter(Mandatory)][string]$ReleaseDirectory,[string]$IsccPath)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$release=(Resolve-Path -LiteralPath $ReleaseDirectory).Path
if (!(Test-Path -LiteralPath (Join-Path $release 'SHA256SUMS.txt')) -or
    !(Test-Path -LiteralPath (Join-Path $release 'tray/DevDeck.Tray.exe'))) { throw 'Supply the extracted Windows RC package.' }
if (!$IsccPath) {
    $command=Get-Command ISCC.exe -ErrorAction SilentlyContinue
    $IsccPath=if ($command) { $command.Source }
    if (!$IsccPath) {
        foreach ($folder in @("${env:ProgramFiles(x86)}\Inno Setup 6","$env:ProgramFiles\Inno Setup 7")) {
            $candidate=Join-Path $folder 'ISCC.exe'
            if(Test-Path -LiteralPath $candidate){$IsccPath=$candidate;break}
        }
    }
}
if (!$IsccPath) { throw 'Inno Setup compiler ISCC.exe is required. Install the official compiler or pass -IsccPath.' }
$out=Join-Path $root 'dist/installer'
New-Item -ItemType Directory -Force $out | Out-Null
& $IsccPath "/DReleaseDir=$release" "/DInstallerOutput=$out" (Join-Path $root 'installer/DEVDECK.iss')
if ($LASTEXITCODE -ne 0) { throw "Installer build failed ($LASTEXITCODE)." }
