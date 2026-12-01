#Requires -Version 7.4
param([string]$DataRoot)
$ErrorActionPreference = 'Stop'
& "$PSScriptRoot/stop.ps1" -DataRoot $DataRoot
& "$PSScriptRoot/start.ps1" -DataRoot $DataRoot
