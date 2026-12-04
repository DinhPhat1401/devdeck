#Requires -Version 7.4
param([Parameter(Mandatory)][string]$CandidateDirectory)
. "$PSScriptRoot/common.ps1"
& "$PSScriptRoot/check-release-version.ps1"
$release=Get-Content -LiteralPath "$Root/config/release.json" -Raw | ConvertFrom-Json
$directory=(Resolve-Path -LiteralPath $CandidateDirectory).Path
$allowed=[IO.Path]::GetFullPath((Join-Path $Root 'dist'))+[IO.Path]::DirectorySeparatorChar
if(!$directory.StartsWith($allowed,[StringComparison]::OrdinalIgnoreCase)) { throw 'Finalize only a candidate directory under this workspace/dist.' }
$cursor=Get-Item -LiteralPath $directory
while($cursor.FullName -ne $Root) { if($cursor.Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)) { throw 'Candidate reparse points require manual review.' };$cursor=$cursor.Parent }
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}elseif($env:ANDROID_SDK_ROOT){$env:ANDROID_SDK_ROOT}else{Join-Path $env:LOCALAPPDATA 'Android/Sdk'}
$tools=Get-ChildItem -LiteralPath (Join-Path $sdk 'build-tools') -Directory | Where-Object Name -match '^\d+\.\d+\.\d+$' | Sort-Object {[version]$_.Name} -Descending | Select-Object -First 1
if(!$tools) { throw 'Android Build Tools are required for actual APK verification.' }
$signer=Join-Path $tools.FullName 'apksigner.bat';$aapt=Join-Path $tools.FullName 'aapt2.exe'
$files=@(Get-ChildItem -LiteralPath $directory -File | Where-Object Extension -In '.exe','.zip','.apk')
if(!$files.Count){throw 'No actual candidate artifacts to finalize.'}
$artifacts=foreach($file in $files | Sort-Object Name) {
    $signature='NOT_APPLICABLE';$android=$null
    if($file.Extension -eq '.exe') { $signature=(Get-AuthenticodeSignature -LiteralPath $file.FullName).Status.ToString() }
    if($file.Extension -eq '.apk') {
        $verification=@(& $signer verify --verbose --print-certs $file.FullName 2>&1);$signatureExit=$LASTEXITCODE
        $isUnsigned=$file.Name.EndsWith('-release-unsigned.apk')
        if($isUnsigned -and $signatureExit -eq 0){throw 'Artifact labelled unsigned unexpectedly has a signature; review its name and provenance.'}
        if(!$isUnsigned -and $signatureExit -ne 0){throw 'APK signature verification failed.'}
        $signature=if($isUnsigned){'UNSIGNED_NOT_INSTALLABLE'}elseif($file.Name.EndsWith('-debug.apk')){'VERIFIED_DEBUG_TEST_IDENTITY'}else{'VERIFIED_SIGNATURE_OWNER_APPROVAL_STILL_REQUIRED'}
        $badging=(& $aapt dump badging $file.FullName | Out-String);if($LASTEXITCODE -ne 0){throw 'APK metadata read failed.'}
        if($badging -notmatch "package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'"){throw 'APK version metadata missing.'}
        $appId=$Matches[1];$code=[int]$Matches[2];$name=$Matches[3]
        if($appId -ne $release.androidApplicationId -or $code -ne $release.androidVersionCode -or $name -ne $release.version){throw 'APK identity/version mismatch.'}
        if($badging -notmatch "minSdkVersion:'24'" -or $badging -notmatch "targetSdkVersion:'36'"){throw 'Actual APK SDK metadata differs from documented compatibility scope.'}
        $manifest=(& $aapt dump xmltree $file.FullName --file AndroidManifest.xml | Out-String);if($LASTEXITCODE -ne 0){throw 'APK manifest read failed.'}
        $debug=$file.Name.EndsWith('-debug.apk')
        if(!$debug -and ($manifest -notmatch 'android:usesCleartextTraffic[^\r\n]*=false' -or $manifest -match 'android:debuggable[^\r\n]*=true')) {throw 'Release APK allows cleartext or debugging.'}
        $archive=[IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            $config=$archive.GetEntry('assets/capacitor.config.json');if(!$config -or !$archive.GetEntry('assets/public/index.html')){throw 'Bundled Android assets/config missing.'}
            $reader=[IO.StreamReader]::new($config.Open());try{$capacitor=$reader.ReadToEnd()|ConvertFrom-Json}finally{$reader.Dispose()}
            if($capacitor.server.url){throw 'Remote development server.url is forbidden.'}
            if($capacitor.appId -ne $release.androidApplicationId){throw 'Capacitor appId mismatch.'}
        } finally {$archive.Dispose()}
        $digestMatch=$verification | Select-String 'certificate SHA-256 digest:' | Select-Object -First 1
        $digest=if($digestMatch){($digestMatch.ToString() -split 'digest:')[1].Trim()}else{$null}
        $android=@{applicationId=$appId;versionCode=$code;versionName=$name;declaredMinSdk=24;targetSdk=36;physicallyVerifiedVersionsForThisArtifact=@();webviewMinimum=111;signerCertificateSha256=$digest;freshInstallSmoke='NOT_PERFORMED';bundledAssets=$true;remoteServerUrl=$false;releaseCleartext=if($debug){'DEBUG_VARIANT'}else{$false}}
    }
    [ordered]@{name=$file.Name;sizeBytes=$file.Length;sha256=(Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant();signingStatus=$signature;android=$android}
}
$source=Get-Content -LiteralPath (Join-Path $directory 'source-manifest.json') -Raw | ConvertFrom-Json
$build=Get-Content -LiteralPath (Join-Path $directory 'build-results.json') -Raw | ConvertFrom-Json
$build.buildTimestampUtc=([DateTimeOffset]$build.buildTimestampUtc).ToUniversalTime().ToString('O')
if($build.result -ne 'PASS'){throw 'Required build steps have not passed; do not finalize candidates.'}
$manifest=[ordered]@{schemaVersion=1;product='DEVDECK';productVersion=$release.version;buildRevision=$source.baseline;sourceState=$build.sourceState;sourceManifestSha256=(Get-FileHash -LiteralPath (Join-Path $directory 'source-manifest.json')).Hash.ToLowerInvariant();buildTimestampUtc=$build.buildTimestampUtc;finalizedTimestampUtc=[DateTimeOffset]::UtcNow.ToString('O');releaseStatus='NOT READY';channel='release-candidate';publicationApproved=$false;blockingFindings=$release.blockingFindings;openGates=$release.openGates;platforms=@{hostTarget='Windows 11 x64 interactive user';hostExactInstallerSmoke='NOT_PERFORMED';androidDeclaredMinimum='API24 (Android7)';androidTargetSdk=36;androidExactArtifactPhysicalTests='NOT_PERFORMED';priorNativeEvidence='Existing Android14 installation only; not this exact APK';otherPlatforms='NOT_TESTED_OR_UNSUPPORTED; see COMPATIBILITY.md'};runtimeDependencies=(Get-Content -LiteralPath "$Root/config/runtime-dependencies.json" -Raw|ConvertFrom-Json);buildEnvironment=$build.environment;commands=$build.commands;artifacts=@($artifacts);integrityNote='Checksums verify bytes; they do not replace trusted signatures or authenticated distribution. Re-finalize after authorized signing or any artifact change. No byte-for-byte reproducibility demonstrated.'}
[IO.File]::WriteAllText((Join-Path $directory 'release-manifest.json'),($manifest|ConvertTo-Json -Depth 16),[Text.UTF8Encoding]::new($false))
$hashes=Get-ChildItem -LiteralPath $directory -File -Recurse | Where-Object Name -ne 'SHA256SUMS.txt' | Sort-Object FullName | ForEach-Object {
    '{0}  {1}' -f (Get-FileHash -LiteralPath $_.FullName).Hash.ToLowerInvariant(),[IO.Path]::GetRelativePath($directory,$_.FullName).Replace('\','/')
}
[IO.File]::WriteAllLines((Join-Path $directory 'SHA256SUMS.txt'),[string[]]$hashes,[Text.UTF8Encoding]::new($false))
"Candidate metadata/checksums finalized: $directory (NOT READY; no publication)."
