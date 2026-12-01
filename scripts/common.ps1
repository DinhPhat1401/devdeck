#Requires -Version 7.4
$ErrorActionPreference = 'Stop'
$Root = Split-Path $PSScriptRoot -Parent
$AgentProject = Join-Path $Root 'windows-agent/DevDeck.slnx'
$Frontend = Join-Path $Root 'frontend'

function Get-Maven {
    $command = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }
    $cached = Get-ChildItem "$env:USERPROFILE/.m2/wrapper/dists/apache-maven-3.9.*" -Filter mvn.cmd -Recurse -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($cached) { return $cached.FullName }
    throw 'Install Maven 3.9.x and add mvn.cmd to PATH.'
}

function Get-DotNet {
    $local = Join-Path $Root '.tools/dotnet/dotnet.exe'
    if (Test-Path $local) { return $local }
    return (Get-Command dotnet.exe -ErrorAction Stop).Source
}

function Invoke-Checked($File, [string[]]$Arguments) {
    & $File @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$File exited with code $LASTEXITCODE" }
}
