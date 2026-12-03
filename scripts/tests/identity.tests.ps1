#Requires -Version 7.4
# Isolated Windows identity regression. Does not alter the installed Host or Windows startup/firewall.
$ErrorActionPreference='Stop'
$workspace=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$testRoot=Join-Path $workspace ('.tools/identity-regression-' + [guid]::NewGuid().ToString('N'))
$first=Join-Path $testRoot 'first'
$second=Join-Path $testRoot 'second'
& "$workspace/scripts/setup.ps1" -Production -DataRoot $first | Out-Null
$before=Get-Content "$first/certificate.json" -Raw | ConvertFrom-Json
$serverId=[IO.File]::ReadAllText("$first/server-id")
$secretHash=(Get-FileHash "$first/secrets.dpapi.json").Hash
& "$workspace/scripts/setup.ps1" -Production -DataRoot $first | Out-Null
& "$workspace/scripts/setup.ps1" -Production -RenewCertificate -DataRoot $first | Out-Null
$renewed=Get-Content "$first/certificate.json" -Raw | ConvertFrom-Json
if ($before.publicKeySha256 -ne $renewed.publicKeySha256 -or $before.fingerprint -eq $renewed.fingerprint -or
    $serverId -ne [IO.File]::ReadAllText("$first/server-id") -or $secretHash -ne (Get-FileHash "$first/secrets.dpapi.json").Hash) { throw 'Renewal did not preserve the existing identity and protected secrets.' }
& "$workspace/scripts/setup.ps1" -Production -DataRoot $second | Out-Null
$other=Get-Content "$second/certificate.json" -Raw | ConvertFrom-Json
if ($other.serverId -eq $renewed.serverId -or $other.publicKeySha256 -eq $renewed.publicKeySha256) { throw 'Independent installations shared identity.' }
$acl=[IO.FileSystemAclExtensions]::GetAccessControl([IO.DirectoryInfo]::new($first),[Security.AccessControl.AccessControlSections]::Access)
$sid=[Security.Principal.WindowsIdentity]::GetCurrent().User.Value
$unexpected=@($acl.GetAccessRules($true,$true,[Security.Principal.SecurityIdentifier]) | Where-Object { $_.AccessControlType -eq 'Allow' -and $_.IdentityReference.Value -notin @($sid,'S-1-5-18') })
if (!$acl.AreAccessRulesProtected -or $unexpected.Count) { throw 'Private DACL was not restricted to the current user and SYSTEM.' }
'PASS: independent IDs/keys, repeat setup without elevation, same-key certificate renewal, unchanged protected secrets and private DACL.'
# Keep private ignored fixtures as reproducible evidence; never include them in packages or diagnostics.
