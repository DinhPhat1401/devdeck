#Requires -Version 7.4
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$release=Get-Content -LiteralPath "$root/config/release.json" -Raw | ConvertFrom-Json
if($release.channel -ne 'release-candidate' -or $release.version -notmatch '^\d+\.\d+\.\d+-rc\.\d+$' -or $release.releaseStatus -ne 'NOT READY') {
    throw 'This pipeline currently supports explicitly NOT READY release candidates only. Stable publication requires a separately reviewed gate transition.'
}
$package=Get-Content -LiteralPath "$root/frontend/package.json" -Raw | ConvertFrom-Json
$lock=Get-Content -LiteralPath "$root/frontend/package-lock.json" -Raw | ConvertFrom-Json -AsHashtable
[xml]$pom=Get-Content -LiteralPath "$root/backend/pom.xml" -Raw
[xml]$props=Get-Content -LiteralPath "$root/windows-agent/Directory.Build.props" -Raw
$gradle=Get-Content -LiteralPath "$root/frontend/android/app/build.gradle" -Raw
$installer=Get-Content -LiteralPath "$root/installer/DEVDECK.iss" -Raw
$runtime=Get-Content -LiteralPath "$root/config/runtime-dependencies.json" -Raw | ConvertFrom-Json
$versions=@($package.version,$lock.version,$lock.packages[''].version,$pom.project.version,$props.Project.PropertyGroup.Version,$props.Project.PropertyGroup.InformationalVersion,$runtime.candidate)
if(@($versions | Where-Object {$_ -ne $release.version}).Count) { throw 'Product version mismatch: update release.json and all component versions together.' }
if($props.Project.PropertyGroup.AssemblyVersion -ne $release.assemblyVersion -or $props.Project.PropertyGroup.FileVersion -ne $release.assemblyVersion) { throw 'Assembly/file version mismatch.' }
if($gradle -notmatch ('versionName\s+"'+[regex]::Escape($release.version)+'"') -or
   $gradle -notmatch ('versionCode\s+'+$release.androidVersionCode+'\b') -or
   $gradle -notmatch ('applicationId\s+"'+[regex]::Escape($release.androidApplicationId)+'"')) { throw 'Android version or application identity mismatch.' }
if($installer -notmatch ('(?m)^AppVersion='+[regex]::Escape($release.version)+'\r?$') -or
   $installer -notmatch ('(?m)^OutputBaseFilename=DEVDECK-Setup-v'+[regex]::Escape($release.version)+'\r?$')) { throw 'Installer version mismatch.' }
if($release.androidVersionCode -le 11) { throw 'Candidate versionCode must exceed the previously distributed code11.' }
foreach($section in @('dependencies','devDependencies')) {
    foreach($entry in $package.$section.PSObject.Properties) {
        if($lock.packages[''].$section.($entry.Name) -ne $entry.Value -or $entry.Value -notmatch '^\d+\.\d+\.\d+([+-][0-9A-Za-z.-]+)?$') { throw 'Frontend direct dependencies must match the lockfile and use exact versions.' }
    }
}
'PASS: product versions, Android update sequence and npm direct dependency lock alignment.'
