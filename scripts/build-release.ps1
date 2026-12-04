#Requires -Version 7.4
param([string]$IsccPath)
. "$PSScriptRoot/common.ps1"
& "$PSScriptRoot/check-release-version.ps1"
& "$PSScriptRoot/tests/release.tests.ps1"
$release=Get-Content -LiteralPath "$Root/config/release.json" -Raw | ConvertFrom-Json
$dependencyEvidence=if($release.dependencyEvidenceDirectory){Join-Path $Root $release.dependencyEvidenceDirectory}else{Join-Path $Root 'audit/phase10/dependencies'}
$out=Join-Path $Root "dist/release/$($release.version)"
if(Test-Path -LiteralPath $out){throw 'Candidate directory already exists. Preserve it; deliberately move it aside before a new build.'}
foreach($tool in @('java','node','npm.cmd','git')){$null=Get-Command $tool -ErrorAction Stop}
$maven=Get-Maven;$dotnet=Get-DotNet
$env:PATH=(Split-Path $dotnet -Parent)+[IO.Path]::PathSeparator+$env:PATH
if(!$IsccPath) {
    $compiler=Get-Command ISCC.exe -ErrorAction SilentlyContinue
    if($compiler){$IsccPath=$compiler.Source}
    foreach($folder in @("${env:ProgramFiles(x86)}/Inno Setup 6","$env:ProgramFiles/Inno Setup 7")) {
        if(!$IsccPath -and (Test-Path -LiteralPath "$folder/ISCC.exe")){$IsccPath="$folder/ISCC.exe"}
    }
}
if(!$IsccPath -or !(Test-Path -LiteralPath $IsccPath -PathType Leaf)){throw 'Provide an approved installed Inno compiler via -IsccPath; no installer is downloaded.'}
$java=(& java -version 2>&1 | Out-String).Trim();if($java -notmatch 'version "21\.'){throw 'Java21 is required.'}
$node=(& node --version | Out-String).Trim();if([int]($node.TrimStart('v').Split('.')[0]) -lt 22){throw 'Node22+ is required for build tooling only.'}
$dotnetVersion=(& $dotnet --version | Out-String).Trim();if($LASTEXITCODE -ne 0 -or $dotnetVersion -notmatch '^10\.0\.'){throw '.NET10 SDK is required.'}
$mavenVersion=(& $maven -version | Select-Object -First 1 | Out-String).Trim();if($LASTEXITCODE -ne 0){throw 'Maven version check failed.'}
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}elseif($env:ANDROID_SDK_ROOT){$env:ANDROID_SDK_ROOT}else{Join-Path $env:LOCALAPPDATA 'Android/Sdk'}
foreach($item in @('platform-tools/adb.exe','platforms/android-36/android.jar','build-tools/36.0.0/aapt2.exe','build-tools/36.0.0/apksigner.bat')){if(!(Test-Path -LiteralPath (Join-Path $sdk $item))){throw 'Install Android SDK Platform/Build Tools36 and Platform Tools through official SDK tooling first.'}}
$env:ANDROID_HOME=$sdk;$env:ANDROID_SDK_ROOT=$sdk
$locks=@(Get-ChildItem -LiteralPath "$Root/windows-agent" -Filter packages.lock.json -Recurse | Where-Object FullName -NotMatch '[\\/](bin|obj)[\\/]')
if($locks.Count -ne 4){throw 'All four .NET project lockfiles are required.'}
$distribution=Get-Content -LiteralPath "$Root/frontend/android/gradle/wrapper/gradle-wrapper.properties" -Raw
if($distribution -notmatch '(?m)^distributionSha256Sum=[0-9a-f]{64}\r?$'){throw 'Gradle wrapper distribution SHA256 must be pinned.'}
$snapshot=Join-Path $Root ('.tools/phase11-source-'+[guid]::NewGuid().ToString('N'))
& "$PSScriptRoot/prepare-release-source.ps1" -Destination $snapshot
$dependencyEvidence=if($release.dependencyEvidenceDirectory){Join-Path $snapshot $release.dependencyEvidenceDirectory}else{Join-Path $snapshot 'audit/phase10/dependencies'}
$environment=[ordered]@{java=$java;node=$node;dotnetSdk=$dotnetVersion;maven=$mavenVersion;powerShell=$PSVersionTable.PSVersion.ToString();os=[Runtime.InteropServices.RuntimeInformation]::OSDescription;architecture=[Runtime.InteropServices.RuntimeInformation]::OSArchitecture.ToString();androidPlatform=36;androidBuildTools='36.0.0';gradle='8.14.3';nodeRequiredAtRuntime=$false}
$dirty=@(& git -C $Root status --porcelain);if($LASTEXITCODE -ne 0){throw 'Cannot determine source state.'}
$sourceState=if($dirty.Count){'WORKING_TREE_SNAPSHOT; baseline plus source-manifest hashes'}else{'CLEAN_COMMIT'}
$log=Join-Path $Root ('.tools/phase11-build-'+[guid]::NewGuid().ToString('N')+'.log')
$commands=@('check-release-version.ps1','prepare-release-source.ps1','dotnet restore --locked-mode (solution and Tray)','build.ps1 (all required tests and Android; no reuse/skip)','build-installer.ps1','package-review.mjs','finalize-release.ps1')
$env:DEVDECK_BUILD_REVISION=(& git -C $Root rev-parse HEAD | Out-String).Trim()
$env:RestoreLockedMode='true'
try {
    Push-Location $snapshot
    try {
        Invoke-Checked $dotnet @('restore','windows-agent/DevDeck.slnx','--locked-mode')
        Invoke-Checked $dotnet @('restore','windows-agent/src/DevDeck.Tray/DevDeck.Tray.csproj','--locked-mode')
        & "$snapshot/scripts/build.ps1" *> $log
        $stages=@(Get-ChildItem -LiteralPath "$snapshot/dist/windows" -Directory)
        if($stages.Count -ne 1){throw 'Expected one Windows stage from this fresh source.'}
        $stage=$stages[0].FullName
        & "$snapshot/scripts/build-installer.ps1" -ReleaseDirectory $stage -IsccPath $IsccPath *>> $log
    } finally {Pop-Location}
    New-Item -ItemType Directory -Path $out -Force | Out-Null
    foreach($file in @("dist/windows/DEVDECK-$($release.version)-windows.zip","dist/installer/DEVDECK-Setup-v$($release.version).exe","dist/android/DEVDECK-$($release.version)-release-unsigned.apk","dist/android/DEVDECK-$($release.version)-debug.apk")) {
        Copy-Item -LiteralPath (Join-Path $snapshot $file) -Destination $out
    }
    Copy-Item -LiteralPath "$snapshot/SOURCE_MANIFEST.json" -Destination "$out/source-manifest.json"
    foreach($file in @('RELEASE_NOTES.md','THIRD_PARTY_NOTICES.md')){Copy-Item -LiteralPath (Join-Path $snapshot $file) -Destination $out}
    Copy-Item -LiteralPath "$snapshot/config/runtime-dependencies.json" -Destination $out
    $sbom=Get-Content -LiteralPath (Join-Path $dependencyEvidence 'sbom.cdx.json') -Raw | ConvertFrom-Json -Depth 100
    $sbom.metadata.component.version=$release.version
    $sbom|ConvertTo-Json -Depth 100|Set-Content -LiteralPath "$out/sbom.cdx.json"
    Copy-Item -LiteralPath (Join-Path $dependencyEvidence 'inventory.json') -Destination "$out/dependency-inventory.json"
    Invoke-Checked 'node' @("$Root/scripts/tests/package-review.mjs",$stage,"$out/package-review.json")
    $result=[ordered]@{result='PASS';meaning='Required assembly/tests passed; security/physical/signing/license release gates remain open';sourceState=$sourceState;buildTimestampUtc=[DateTimeOffset]::UtcNow.ToString('O');environment=$environment;commands=$commands;exactArtifactInstallSmoke='NOT_PERFORMED';physicalTests='NOT_PERFORMED';logPolicy='Raw build log retained privately under workspace/.tools; no upload'}
    $result|ConvertTo-Json -Depth 8|Set-Content -LiteralPath "$out/build-results.json"
    & "$Root/scripts/finalize-release.ps1" -CandidateDirectory $out
    & "$Root/scripts/verify-release.ps1" -CandidateDirectory $out
    Write-Host "Candidate only (NOT READY): $out"
    Write-Host "Private build log: $log"
} catch {
    # Do not emit private command contents/credentials or leave a success manifest after failure.
    Write-Host "Release preparation failed. Inspect the private build log if created: $log"
    throw
}
