#Requires -Version 7.4
$ErrorActionPreference='Stop'
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$fixture=[IO.Path]::GetFullPath((Join-Path $workspace ('.tools/uninstall-regression-'+[guid]::NewGuid().ToString('N'))))
if(!$fixture.StartsWith([IO.Path]::GetFullPath($workspace).TrimEnd('\')+'\.tools\',[StringComparison]::OrdinalIgnoreCase)) { throw 'Unsafe test root.' }
$previousLocal=$env:LOCALAPPDATA
try {
    $env:LOCALAPPDATA=Join-Path $fixture 'local'
    $profile=Join-Path $env:LOCALAPPDATA 'DEVDECK/production'
    $absolute=[IO.Path]::GetFullPath($profile)
    if(!$absolute.StartsWith($fixture+'\',[StringComparison]::OrdinalIgnoreCase)) { throw 'Unsafe deletion fixture.' }
    & "$workspace/scripts/setup.ps1" -Production -DataRoot $absolute | Out-Null
    $marker=Join-Path $absolute 'must-retain.txt'; Set-Content -LiteralPath $marker 'isolated-test'
    $rejected=$false
    try { & "$workspace/scripts/remove-user-data.ps1" -ConfirmDeletion:$false } catch { $rejected=$true }
    if(!$rejected -or !(Test-Path -LiteralPath $marker)) { throw 'Deletion without explicit confirmation was not rejected.' }
    $lease=[IO.File]::Open((Join-Path $absolute 'owner.lock'),'OpenOrCreate','ReadWrite','None')
    try {
        $rejected=$false
        try { & "$workspace/scripts/remove-user-data.ps1" -ConfirmDeletion } catch { $rejected=$true }
        if(!$rejected -or !(Test-Path -LiteralPath $marker)) { throw 'Active lease did not protect the profile.' }
    } finally { $lease.Dispose() }
    $outside=Join-Path $fixture 'unrelated'; New-Item -ItemType Directory -Path $outside -Force | Out-Null
    Set-Content -LiteralPath (Join-Path $outside 'retain.txt') 'unrelated-marker'
    $junction=Join-Path $absolute 'review-required'
    New-Item -ItemType Junction -Path $junction -Target $outside | Out-Null
    $rejected=$false
    try { & "$workspace/scripts/remove-user-data.ps1" -ConfirmDeletion } catch { $rejected=$true }
    if(!$rejected -or !(Test-Path -LiteralPath $marker) -or !(Test-Path -LiteralPath (Join-Path $outside 'retain.txt'))) { throw 'Reparse point protection failed.' }
    # Remove only the verified fixture junction itself, never its target.
    if([IO.Path]::GetFullPath($junction) -ne (Join-Path $absolute 'review-required')) { throw 'Unexpected junction target.' }
    [IO.Directory]::Delete($junction,$false)
    & "$workspace/scripts/remove-user-data.ps1" -ConfirmDeletion
    if((Test-Path -LiteralPath $absolute) -or !(Test-Path -LiteralPath (Join-Path $outside 'retain.txt'))) { throw 'Confirmed isolated cleanup failed or affected unrelated data.' }
    'PASS: confirmation required, active-lease rejection, reparse rejection before deletion, isolated confirmed deletion and unrelated-data retention.'
} finally { $env:LOCALAPPDATA=$previousLocal }
