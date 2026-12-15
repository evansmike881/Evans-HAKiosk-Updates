[CmdletBinding()]
param(
    [ValidateSet('Release', 'Debug')][string]$Variant = 'Release',
    [string]$ReleaseNotes = '',
    [string]$ReleaseNotesFile = '',
    [ValidatePattern('^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$')]
    [string]$Repository = 'evansmike881/Evans-HAKiosk-Updates',
    [switch]$UseExistingBuild
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).ProviderPath
$variantName = $Variant.ToLowerInvariant()
if ($ReleaseNotesFile) {
    $ReleaseNotes = Get-Content -LiteralPath $ReleaseNotesFile -Raw -Encoding UTF8
}

# The Gradle wrapper's -p argument also works when this project is on a UNC share.
if (-not $UseExistingBuild) {
    & (Join-Path $projectRoot 'gradlew.bat') -p $projectRoot "assemble$Variant" --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed; no update bundle was prepared." }
}

$apkDirectory = Join-Path $projectRoot "app\build\outputs\apk\$variantName"
$metadata = Get-Content -LiteralPath (Join-Path $apkDirectory 'output-metadata.json') -Raw | ConvertFrom-Json
if ($metadata.applicationId -ne 'com.evans.hakiosk' -or @($metadata.elements).Count -ne 1) {
    throw 'Expected one universal com.evans.hakiosk APK.'
}
$artifact = @($metadata.elements)[0]
$code = [int]$artifact.versionCode
$version = [string]$artifact.versionName
if ($code -le 0 -or $version -notmatch '^[A-Za-z0-9._-]+$') { throw 'Invalid APK version metadata.' }
$apk = Join-Path $apkDirectory $artifact.outputFile
if (-not (Test-Path -LiteralPath $apk -PathType Leaf)) { throw "APK not found: $apk" }

$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk) {
    $localProperties = Join-Path $projectRoot 'local.properties'
    if (Test-Path -LiteralPath $localProperties) {
        $match = [regex]::Match((Get-Content -LiteralPath $localProperties -Raw), '(?m)^sdk\.dir=(.+)$')
        if ($match.Success) { $sdk = $match.Groups[1].Value.Trim().Replace('\:', ':').Replace('\\', '\') }
    }
}
if (-not $sdk) { throw 'Set ANDROID_HOME or sdk.dir in local.properties so the APK can be verified.' }
$buildTools = Get-ChildItem -LiteralPath (Join-Path $sdk 'build-tools') -Directory |
    Where-Object { $_.Name -match '^\d+\.\d+\.\d+$' } |
    Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1
if (-not $buildTools) { throw 'Android SDK build-tools are missing.' }
$signer = Join-Path $buildTools.FullName 'apksigner.bat'
$aapt = Join-Path $buildTools.FullName 'aapt.exe'
$signatures = (& $signer verify --print-certs $apk) -join "`n"
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
$badging = (& $aapt dump badging $apk) -join "`n"
if ($LASTEXITCODE -ne 0) { throw 'Unable to inspect APK package/version.' }
$apkCode = [regex]::Match($badging, "versionCode='(\d+)'").Groups[1].Value
$apkVersion = [regex]::Match($badging, "versionName='([^']+)'").Groups[1].Value
$apkPackage = [regex]::Match($badging, "package: name='([^']+)'").Groups[1].Value
if ($apkPackage -ne 'com.evans.hakiosk' -or $apkCode -ne [string]$code -or $apkVersion -ne $version) {
    throw 'APK and output-metadata.json disagree; rebuild before publishing.'
}
$certificate = [regex]::Match($signatures, 'certificate SHA-256 digest: ([a-fA-F0-9]+)').Groups[1].Value
if (-not $certificate) { throw 'Could not read APK signing certificate fingerprint.' }

$tag = "v$version"
$output = Join-Path $projectRoot "build\updates\$variantName\$code"
New-Item -ItemType Directory -Force -Path $output | Out-Null
$assetName = 'Evans-HAKiosk.apk'
$assetPath = Join-Path $output $assetName
Copy-Item -LiteralPath $apk -Destination $assetPath -Force
$manifest = [ordered]@{
    versionCode = $code
    versionName = $version
    # Pin to this release: latest.json and its APK cannot drift between releases.
    apkUrl = "https://github.com/$Repository/releases/download/$tag/$assetName"
    releaseNotes = $ReleaseNotes
}
$utf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $output 'latest.json'), (($manifest | ConvertTo-Json -Depth 5) + "`n"), $utf8)
[IO.File]::WriteAllText((Join-Path $output 'release-notes.md'), ($ReleaseNotes.TrimEnd() + "`n"), $utf8)
$hash = (Get-FileHash -LiteralPath $assetPath -Algorithm SHA256).Hash.ToLowerInvariant()
[IO.File]::WriteAllText((Join-Path $output 'Evans-HAKiosk.apk.sha256'), "$hash  $assetName`n", $utf8)
$latestUrl = "https://github.com/$Repository/releases/latest/download/latest.json"
$instructions = @"
Evans-HAKiosk update bundle
Variant: $Variant
Version: $version ($code)
APK signing certificate SHA-256: $certificate

1. Open https://github.com/$Repository/releases/new
2. Use tag $tag and title Evans-HAKiosk $version.
3. Paste the text from release-notes.md and attach Evans-HAKiosk.apk, latest.json,
   and Evans-HAKiosk.apk.sha256 from this folder to the same draft release.
4. Publish as a normal release and make it the latest release (not a prerelease).
5. Check that $latestUrl is downloadable without signing in.
6. On each tablet save that URL in PIN Settings, check for updates, then install.

Keep this release's tag/asset filenames unchanged. Do not upload keystore files
or passwords. Tablets accept only the signing certificate already installed.
This script prepares local files only; it does not publish to GitHub.
"@
[IO.File]::WriteAllText((Join-Path $output 'release-instructions.txt'), $instructions, $utf8)
if ($Variant -eq 'Debug') {
    Write-Warning 'This bundle uses the debug signing key. Only tablets installed with this same debug key can accept it.'
}
Write-Host "Prepared $Variant update $version ($code): $output"
Write-Host "Signing certificate SHA-256: $certificate"
Write-Host "Create release tag: $tag"
Write-Host "Tablet update URL: $latestUrl"
