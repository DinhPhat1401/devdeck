#Requires -Version 7.4
param([Parameter(Mandatory)][switch]$ConfirmDeletion)
# Only the default current-user profile is eligible; custom profiles must be reviewed manually.
. "$PSScriptRoot/production-common.ps1"
if (!$ConfirmDeletion) { throw 'Explicit deletion confirmation required.' }
$expected=[IO.Path]::GetFullPath((Join-Path $env:LOCALAPPDATA 'DEVDECK/production'))
if (!(Test-Path -LiteralPath $expected)) { return }
$resolved=(Resolve-Path -LiteralPath $expected).Path
if (![StringComparer]::OrdinalIgnoreCase.Equals($resolved,$expected) -or (Get-Item -LiteralPath $resolved).Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)) { throw 'Unexpected profile target.' }
$null=Get-ProductionConfig $resolved
$null=Get-ProductionSecrets $resolved
$null=[guid]::Parse([IO.File]::ReadAllText((Join-Path $resolved 'server-id')).Trim())
$lease=[IO.File]::Open((Join-Path $resolved 'owner.lock'),'OpenOrCreate','ReadWrite','None')
try {
    $state=Get-RunState $resolved
    if ($state) { foreach($key in @('manager','backend','agent')) { if (Get-OwnedProcess $state[$key]) { throw 'Stop the owned Host first.' } } }
    $entries=@(Get-ChildItem -LiteralPath $resolved -Force -Recurse)
    if (@($entries | Where-Object { $_.Attributes.HasFlag([IO.FileAttributes]::ReparsePoint) }).Count) { throw 'Reparse points require manual review; no profile deletion was attempted.' }
    $prefix=$resolved.TrimEnd('\')+'\'
    $children=@(Get-ChildItem -LiteralPath $resolved -Force | Where-Object Name -ne 'owner.lock')
    foreach($child in $children) {
        $target=[IO.Path]::GetFullPath($child.FullName)
        if (!$target.StartsWith($prefix,[StringComparison]::OrdinalIgnoreCase)) { throw 'Deletion target outside current-user profile.' }
    }
    foreach($child in $children) { Remove-Item -LiteralPath $child.FullName -Recurse -Force -ErrorAction Stop }
} finally { $lease.Dispose() }
Remove-Item -LiteralPath (Join-Path $resolved 'owner.lock') -Force -ErrorAction Stop
# Nonrecursive final removal fails safely if another process creates new files.
[IO.Directory]::Delete($resolved,$false)
