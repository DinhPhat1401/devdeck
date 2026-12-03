#Requires -Version 7.4
param([string]$Destination)
$ErrorActionPreference='Stop'
$workspace=[IO.Path]::GetFullPath((Split-Path $PSScriptRoot -Parent))
if(!$Destination) { $Destination=Join-Path $workspace ('.tools/release-source-'+[guid]::NewGuid().ToString('N')) }
$target=[IO.Path]::GetFullPath($Destination)
$allowed=Join-Path $workspace '.tools'
if(![StringComparer]::OrdinalIgnoreCase.Equals([IO.Path]::GetDirectoryName($target),$allowed)) { throw 'Source snapshot must be a new directory under workspace/.tools.' }
if((Test-Path -LiteralPath $target) -and (Get-Item -LiteralPath $target).Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)) { throw 'Snapshot destination must not be a reparse point.' }
if((Test-Path -LiteralPath $target) -and @(Get-ChildItem -LiteralPath $target -Force).Count) { throw 'Refusing a nonempty snapshot; build from a fresh directory.' }
foreach($part in @($workspace,$allowed)) { if((Test-Path -LiteralPath $part) -and (Get-Item -LiteralPath $part).Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)) { throw 'Reparse source/snapshot roots require manual review.' } }
$relative=@(& git -C $workspace -c core.quotePath=false ls-files --cached --others --exclude-standard)
if($LASTEXITCODE -ne 0) { throw 'Read tracked and nonignored source from the repository first.' }
$sourceFiles=@()
foreach($name in ($relative | Sort-Object -Unique)) {
    # Generated verification output is separate from build inputs to avoid circular artifact hashes.
    if($name -match '^audit/phase10/evidence/' -or $name -match '(^|/)(\.git|\.tools|\.cache|node_modules|target|dist|bin|obj|build|\.gradle|test-results|playwright-report)(/|$)') { continue }
    if($name -match '\.(p12|pfx|jks|keystore|key|pem)$' -or $name -match '(^|/)(production\.json|secrets\.dpapi\.json|server-id|paired-devices\.json|local\.properties)$' -or ($name -match '(^|/)\.env($|\.)' -and $name -notmatch '(^|/)\.env\.example$')) { throw 'Sensitive/private configuration path is not eligible for a source snapshot.' }
    $source=[IO.Path]::GetFullPath((Join-Path $workspace $name)); $destinationFile=[IO.Path]::GetFullPath((Join-Path $target $name))
    if(!$source.StartsWith($workspace.TrimEnd('\')+'\',[StringComparison]::OrdinalIgnoreCase) -or !$destinationFile.StartsWith($target.TrimEnd('\')+'\',[StringComparison]::OrdinalIgnoreCase)) { throw 'Source path escapes snapshot boundary.' }
    if(!(Test-Path -LiteralPath $source -PathType Leaf)) { throw 'Tracked source is missing; resolve the working tree before packaging.' }
    $cursor=Get-Item -LiteralPath $source
    while($cursor -and $cursor.FullName -ne $workspace) { if($cursor.Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)) { throw 'Source reparse points require manual review.' }; $cursor=if($cursor -is [IO.FileInfo]) { $cursor.Directory } else { $cursor.Parent } }
    $sourceFiles+=@{relative=$name;source=$source;destination=$destinationFile}
}
New-Item -ItemType Directory -Force -Path $target | Out-Null
$manifest=foreach($file in $sourceFiles) {
    New-Item -ItemType Directory -Force -Path ([IO.Path]::GetDirectoryName($file.destination)) | Out-Null
    Copy-Item -LiteralPath $file.source -Destination $file.destination -ErrorAction Stop
    @{path=$file.relative;sha256=(Get-FileHash -LiteralPath $file.destination -Algorithm SHA256).Hash.ToLowerInvariant()}
}
$head=(& git -C $workspace rev-parse HEAD | Out-String).Trim()
[IO.File]::WriteAllText((Join-Path $target 'SOURCE_MANIFEST.json'),(@{schemaVersion=1;baseline=$head;scope='Tracked plus nonignored working source; generated evidence excluded; no private profiles or Git metadata';files=@($manifest)} | ConvertTo-Json -Depth 4),[Text.UTF8Encoding]::new($false))
Write-Host "Sanitized source snapshot: $target ($($sourceFiles.Count) files)."
