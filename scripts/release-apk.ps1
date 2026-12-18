# Windows release signing; no credentials or private keys belong in Git.
[CmdletBinding(DefaultParameterSetName='Sign')]
param(
    [Parameter(ParameterSetName='Sign')][string]$UnsignedApk,
    [Parameter(ParameterSetName='Sign')][string]$OutputApk,
    [Parameter(Mandatory, ParameterSetName='Verify')][string]$VerifyApk,
    [string]$BuildToolsDir,
    [string]$SigningDir = (Join-Path $env:LOCALAPPDATA 'MashhadHomeSigning')
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$package = 'shop.mashhad.home'
$expected = '73d34f47b30a13bad89d279c06bac3b783154c65f6b9d434b43d84402d878bb7'
if (!$BuildToolsDir) {
    $sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
    $BuildToolsDir = Join-Path $sdk 'build-tools\35.0.0'
}
$apksigner = Join-Path $BuildToolsDir 'apksigner.bat'
$aapt = Join-Path $BuildToolsDir 'aapt.exe'
if (!(Test-Path -LiteralPath $apksigner -PathType Leaf) -or !(Test-Path -LiteralPath $aapt -PathType Leaf)) {
    throw 'Android SDK Build Tools 35.0.0 not found; supply -BuildToolsDir.'
}

function Assert-AppPackage([string]$Path) {
    $info = & $aapt dump badging $Path
    if ($LASTEXITCODE -ne 0) { throw 'APK metadata could not be read.' }
    $line = ($info | Where-Object { $_ -match '^package:' } | Select-Object -First 1)
    if ($line -notmatch "^package: name='$([regex]::Escape($package))' ") {
        throw 'Not a Mashhad Home APK; refusing to continue.'
    }
}

function Assert-ReleaseSignature([string]$Path) {
    $certs = & $apksigner verify --verbose --print-certs $Path
    if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
    $pattern = '(?im)^Signer #\d+ certificate SHA-256 digest:\s*([0-9a-f]{64})[ \t]*\r?$'
    $found = [regex]::Matches(($certs -join [Environment]::NewLine), $pattern)
    if ($found.Count -ne 1 -or $found[0].Groups[1].Value -ine $expected) {
        throw 'The APK does not have exactly one approved Mashhad Home release signer.'
    }
}

if ($PSCmdlet.ParameterSetName -eq 'Verify') {
    $apk = (Get-Item -LiteralPath $VerifyApk).FullName
    Assert-AppPackage $apk
    Assert-ReleaseSignature $apk
    Write-Output "Verified $package SHA-256: $expected"
    return
}

$repo = Split-Path -Parent $PSScriptRoot
if (!$UnsignedApk) { $UnsignedApk = Join-Path $repo 'app\build\outputs\apk\release\app-release-unsigned.apk' }
if (!$OutputApk) { $OutputApk = Join-Path $repo 'app\build\outputs\apk\release\mashhad-home-release.apk' }
$inputFile = Get-Item -LiteralPath $UnsignedApk
if ($inputFile.Extension -ine '.apk') { throw 'Expected an APK input file.' }
$outputFile = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputApk)
if ([IO.Path]::GetExtension($outputFile) -ine '.apk') { throw 'The output name must end with .apk.' }
if (Test-Path -LiteralPath $outputFile) { throw 'Output already exists; choose a fresh path with -OutputApk.' }
if (!(Test-Path -LiteralPath ([IO.Path]::GetDirectoryName($outputFile)) -PathType Container)) { throw 'The output folder must already exist.' }
Assert-AppPackage $inputFile.FullName

$ks = (Get-Item -LiteralPath (Join-Path $SigningDir 'mashhad-home-release.p12')).FullName
$sealed = Get-Content -LiteralPath (Join-Path $SigningDir 'mashhad-home-password.dpapi') -Raw
$secret = ConvertTo-SecureString $sealed.Trim()
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
$passName = 'MASHHAD_HOME_SIGN_' + [guid]::NewGuid().ToString('N')
$tempApk = Join-Path ([IO.Path]::GetDirectoryName($outputFile)) ('.signing-' + [guid]::NewGuid().ToString('N') + '.apk')
try {
    try {
        [Environment]::SetEnvironmentVariable($passName, [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr), 'Process')
        & $apksigner sign --ks $ks --ks-type PKCS12 --ks-key-alias mashhad-home-release --ks-pass "env:$passName" --v4-signing-enabled false --out $tempApk $inputFile.FullName
        if ($LASTEXITCODE -ne 0) { throw 'Could not sign the APK with the local release key.' }
    } finally {
        [Environment]::SetEnvironmentVariable($passName, $null, 'Process')
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
        $secret.Dispose()
    }
    Assert-AppPackage $tempApk
    Assert-ReleaseSignature $tempApk
    [IO.File]::Move($tempApk, $outputFile)
    Write-Output "Signed and verified: $outputFile"
    Write-Output "SHA-256 certificate fingerprint: $expected"
} finally {
    if (Test-Path -LiteralPath $tempApk -PathType Leaf) { Remove-Item -LiteralPath $tempApk }
}
