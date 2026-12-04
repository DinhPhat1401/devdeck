#Requires -Version 7.4
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$fixture=Join-Path $root ('.tools/release-tests-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path "$fixture/scripts" -Force | Out-Null
foreach($name in @('config/release.json','config/runtime-dependencies.json','frontend/package.json','frontend/package-lock.json','backend/pom.xml','windows-agent/Directory.Build.props','frontend/android/app/build.gradle','installer/DEVDECK.iss','scripts/check-release-version.ps1')) {
    $destination=Join-Path $fixture $name
    New-Item -ItemType Directory -Path (Split-Path $destination -Parent) -Force|Out-Null
    Copy-Item -LiteralPath (Join-Path $root $name) -Destination $destination
}
& "$fixture/scripts/check-release-version.ps1" | Out-Null
function MustReject([scriptblock]$Action){$rejected=$false;try{& $Action|Out-Null}catch{$rejected=$true};if(!$rejected){throw 'Release guard accepted invalid fixture.'}}
$package=Get-Content "$fixture/frontend/package.json" -Raw
$release=Get-Content "$fixture/config/release.json" -Raw | ConvertFrom-Json
[IO.File]::WriteAllText("$fixture/frontend/package.json",$package.Replace($release.version,'0.0.0-invalid'))
MustReject {& "$fixture/scripts/check-release-version.ps1"}
[IO.File]::WriteAllText("$fixture/frontend/package.json",$package)
$gradle=Get-Content "$fixture/frontend/android/app/build.gradle" -Raw
[IO.File]::WriteAllText("$fixture/frontend/android/app/build.gradle",$gradle.Replace("versionCode $($release.androidVersionCode)","versionCode $($release.androidVersionCode - 1)"))
MustReject {& "$fixture/scripts/check-release-version.ps1"}
[IO.File]::WriteAllText("$fixture/frontend/android/app/build.gradle",$gradle)
$candidate=Join-Path $fixture 'candidate';New-Item -ItemType Directory -Path $candidate|Out-Null
[IO.File]::WriteAllText("$candidate/payload.txt",'approved bytes')
$payload=Get-Item "$candidate/payload.txt";$hash=(Get-FileHash $payload.FullName).Hash
@{releaseStatus='NOT READY';channel='release-candidate';publicationApproved=$false;artifacts=@(@{name='payload.txt';sizeBytes=$payload.Length;sha256=$hash})}|ConvertTo-Json -Depth 5|Set-Content "$candidate/release-manifest.json"
Get-ChildItem $candidate -File|ForEach-Object {'{0}  {1}' -f (Get-FileHash $_.FullName).Hash,$_.Name}|Set-Content "$candidate/SHA256SUMS.txt"
& "$root/scripts/verify-release.ps1" -CandidateDirectory $candidate|Out-Null
Add-Content "$candidate/payload.txt" 'tampered'
MustReject {& "$root/scripts/verify-release.ps1" -CandidateDirectory $candidate}
[IO.File]::WriteAllText("$candidate/SHA256SUMS.txt",(('0'*64)+'  ../outside.txt'))
MustReject {& "$root/scripts/verify-release.ps1" -CandidateDirectory $candidate}
'PASS: version mismatch, Android downgrade, checksum tampering and path traversal rejected; valid fixtures accepted. No system/real device changes.'
