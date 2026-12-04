#Requires -Version 7.4
param([Parameter(Mandatory)][string]$CandidateDirectory)
$ErrorActionPreference='Stop'
$directory=(Resolve-Path -LiteralPath $CandidateDirectory).Path
if((Get-Item -LiteralPath $directory).Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)){throw 'Reparse candidate root rejected.'}
$files=@(Get-ChildItem -LiteralPath $directory -File -Recurse)
if(@(Get-ChildItem -LiteralPath $directory -Recurse -Force | Where-Object {$_.Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)}).Count){throw 'Reparse candidate content rejected.'}
$seen=[Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
foreach($line in Get-Content -LiteralPath "$directory/SHA256SUMS.txt") {
    if($line -notmatch '^([0-9a-fA-F]{64})  (.+)$'){throw 'Invalid checksum row.'}
    $expected=$Matches[1];$relative=$Matches[2]
    if([IO.Path]::IsPathRooted($relative) -or $relative -match '(^|[\\/])\.\.([\\/]|$)' -or $relative.Contains(':') -or !$seen.Add($relative)){throw 'Unsafe/duplicate checksum path.'}
    $path=[IO.Path]::GetFullPath((Join-Path $directory $relative))
    if(!$path.StartsWith($directory+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase) -or !(Test-Path -LiteralPath $path -PathType Leaf)){throw 'Checksum path missing or escapes candidate.'}
    if((Get-FileHash -LiteralPath $path).Hash -ne $expected){throw 'Candidate checksum mismatch.'}
}
foreach($file in $files | Where-Object Name -ne 'SHA256SUMS.txt') {
    $relative=[IO.Path]::GetRelativePath($directory,$file.FullName).Replace('\','/')
    if(!$seen.Contains($relative)){throw 'Unlisted candidate file; re-review/re-finalize after changes.'}
    if($relative -match '\.(p12|pfx|jks|keystore|key|pem)$' -or $relative -match '(^|/)(secrets\.dpapi\.json|production\.json|paired-devices\.json|local\.properties)$'){throw 'Private material forbidden in candidates.'}
}
$manifest=Get-Content -LiteralPath "$directory/release-manifest.json" -Raw|ConvertFrom-Json
if($manifest.releaseStatus -ne 'NOT READY' -or $manifest.channel -ne 'release-candidate' -or $manifest.publicationApproved){throw 'This verifier does not approve a stable/public release.'}
foreach($artifact in $manifest.artifacts) {
    if($artifact.name -ne [IO.Path]::GetFileName($artifact.name)){throw 'Artifact name must be a basename.'}
    $file=Get-Item -LiteralPath (Join-Path $directory $artifact.name)
    if($file.Length -ne $artifact.sizeBytes -or (Get-FileHash -LiteralPath $file.FullName).Hash -ne $artifact.sha256){throw 'Artifact manifest/hash mismatch.'}
}
"PASS: all $($seen.Count) candidate files/checksums and manifest artifact sizes/hashes verified. NOT READY is preserved."
