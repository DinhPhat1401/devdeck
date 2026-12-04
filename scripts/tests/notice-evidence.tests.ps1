#Requires -Version 7.4
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$fixture=Join-Path $root ('.tools/notice-evidence-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path "$fixture/scripts","$fixture/config","$fixture/backend","$fixture/audit/phase11/resume/dependencies" -Force|Out-Null
try {
    Copy-Item "$root/scripts/prepare-notices.ps1" "$fixture/scripts"
    Copy-Item "$root/config/release.json" "$fixture/config"
    Copy-Item "$root/backend/pom.xml" "$fixture/backend"
    Copy-Item "$root/THIRD_PARTY_NOTICES.md" $fixture
    $evidence=Join-Path $fixture 'audit/phase11/resume/dependencies'
    Copy-Item "$root/audit/phase11/resume/dependencies/inventory.json","$root/audit/phase11/resume/dependencies/sbom.cdx.json" $evidence
    $inventory=Get-Content "$evidence/inventory.json" -Raw|ConvertFrom-Json
    $saved=Get-Content "$evidence/inventory.json" -Raw
    $jackson=$inventory.components|Where-Object name -EQ 'com.fasterxml.jackson.core:jackson-databind'
    $jackson.version='2.21.4'
    $inventory|ConvertTo-Json -Depth 30|Set-Content "$evidence/inventory.json"
    $failed=$false;try{& "$fixture/scripts/prepare-notices.ps1" -Destination "$fixture/rejected"}catch{$failed=$true}
    if(!$failed -or (Test-Path "$fixture/rejected")){throw 'Stale dependency evidence was packaged'}
    [IO.File]::WriteAllText("$evidence/inventory.json",$saved)
    & "$fixture/scripts/prepare-notices.ps1" -Destination "$fixture/valid"
    $sbom=Get-Content "$fixture/valid/sbom.cdx.json" -Raw|ConvertFrom-Json -Depth 100
    $expectedVersion=(Get-Content "$fixture/config/release.json" -Raw|ConvertFrom-Json).version
    if($sbom.metadata.component.version -ne $expectedVersion -or !(Test-Path "$fixture/valid/THIRD_PARTY_NOTICES.md")){throw 'Current matching notices were not prepared'}
    'PASS: stale patched-dependency evidence rejected before copy; matching inventory/SBOM/notices accepted.'
} finally {
    $absolute=[IO.Path]::GetFullPath($fixture);$allowed=[IO.Path]::GetFullPath("$root/.tools")+[IO.Path]::DirectorySeparatorChar
    if(!$absolute.StartsWith($allowed,[StringComparison]::OrdinalIgnoreCase)){throw 'Unsafe fixture cleanup'}
    Remove-Item -LiteralPath $absolute -Recurse -Force
}
