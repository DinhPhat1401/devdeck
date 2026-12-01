#Requires -Version 7.4
param([switch]$Production, [string]$DataRoot, [switch]$RenewCertificate)
if (!$Production) {
    if ($RenewCertificate) { throw 'Use -Production with -RenewCertificate.' }
    . "$PSScriptRoot/common.ps1"
    $maven = Get-Maven
    $dotnet = Get-DotNet
    Invoke-Checked $maven @('-v')
    if (-not ((& $dotnet --list-sdks) -match '^10\.')) { throw 'Install the .NET 10 SDK.' }
    Invoke-Checked 'npm.cmd' @('--prefix', $Frontend, 'ci')
    Invoke-Checked $dotnet @('restore', $AgentProject)
    Invoke-Checked $maven @('-ntp', '-f', "$Root/backend/pom.xml", 'test-compile')
    return
}
. "$PSScriptRoot/production-common.ps1"
$DataRoot = Get-ProductionRoot $DataRoot
New-Item -ItemType Directory -Force -Path $DataRoot | Out-Null
$lockPath = Join-Path $DataRoot 'owner.lock'
$lock = [IO.File]::Open($lockPath, 'OpenOrCreate', 'ReadWrite', 'None')
try {
    $configPath = Join-Path $DataRoot 'production.json'
    if (!(Test-Path -LiteralPath $configPath)) {
        Copy-Item -LiteralPath (Join-Path $InstallRoot 'config/production.example.json') -Destination $configPath
    }
    if (!(Test-Path -LiteralPath (Join-Path $DataRoot 'apps.json'))) {
        Copy-Item -LiteralPath (Join-Path $InstallRoot 'config/apps.example.json') -Destination (Join-Path $DataRoot 'apps.json')
    }
    $config = Get-ProductionConfig $DataRoot
    $secretPath = Join-Path $DataRoot 'secrets.dpapi.json'
    if (!(Test-Path -LiteralPath $secretPath)) {
        $secrets = @{}
        foreach ($name in 'agent','operator','browser','tls') { $secrets[$name] = Protect-LocalSecret (New-RandomSecret) }
        Write-JsonAtomic $secretPath $secrets
    }
    $certPath = Join-Path $DataRoot 'server.p12'
    if ($RenewCertificate -or !(Test-Path -LiteralPath $certPath)) {
        $secrets = Get-ProductionSecrets $DataRoot
        $rsa = [Security.Cryptography.RSA]::Create(3072)
        try {
            $request = [Security.Cryptography.X509Certificates.CertificateRequest]::new('CN=DEVDECK', $rsa,
                [Security.Cryptography.HashAlgorithmName]::SHA256, [Security.Cryptography.RSASignaturePadding]::Pkcs1)
            $san = [Security.Cryptography.X509Certificates.SubjectAlternativeNameBuilder]::new()
            $san.AddIpAddress([Net.IPAddress]::Loopback)
            if ($config.wifiEnabled) { $san.AddIpAddress([Net.IPAddress]::Parse($config.wifiAddress)) }
            $request.CertificateExtensions.Add($san.Build())
            $usages = [Security.Cryptography.OidCollection]::new()
            $null = $usages.Add([Security.Cryptography.Oid]::new('1.3.6.1.5.5.7.3.1'))
            $request.CertificateExtensions.Add([Security.Cryptography.X509Certificates.X509EnhancedKeyUsageExtension]::new($usages, $false))
            $cert = $request.CreateSelfSigned([DateTimeOffset]::UtcNow.AddMinutes(-5), [DateTimeOffset]::UtcNow.AddDays(180))
            try {
                $temp = "$certPath.$([guid]::NewGuid().ToString('N')).tmp"
                try {
                    [IO.File]::WriteAllBytes($temp, $cert.Export([Security.Cryptography.X509Certificates.X509ContentType]::Pkcs12, $secrets.tls))
                    [IO.File]::Move($temp, $certPath, $true)
                } finally { if ([IO.File]::Exists($temp)) { [IO.File]::Delete($temp) } }
                [IO.File]::WriteAllText((Join-Path $DataRoot 'server-public.pem'), $cert.ExportCertificatePem())
                Write-JsonAtomic (Join-Path $DataRoot 'certificate.json') @{
                    fingerprint=$cert.GetCertHashString([Security.Cryptography.HashAlgorithmName]::SHA256)
                    expires=$cert.NotAfter.ToUniversalTime().ToString('O')
                    wifiAddress=$(if ($config.wifiEnabled) { $config.wifiAddress } else { '' })
                }
            } finally { $cert.Dispose() }
        } finally { $rsa.Dispose() }
    }
    Write-Host "Production configuration ready in $DataRoot."
    if ($RenewCertificate) { Write-Host 'Verify the new fingerprint locally and re-pair each Android device before resuming use.' }
} finally { $lock.Dispose() }
