param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$KeyDirectory,
    [string]$Output
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (!$Sdk) { $Sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if (!$KeyDirectory) { $KeyDirectory = Join-Path $root 'work\signing' }
if (!$Output) {
    $metadata = Join-Path $root 'app\build\outputs\apk\release\output-metadata.json'
    if (!(Test-Path -LiteralPath $metadata)) { throw 'Build :app:assembleRelease first.' }
    $version = (Get-Content -Raw -LiteralPath $metadata | ConvertFrom-Json).elements[0].versionName
    if ($version -notmatch '^[0-9]+(\.[0-9]+){2}([-+][a-zA-Z0-9.-]+)?$') { throw 'Invalid release version.' }
    $Output = Join-Path $root "outputs\LayerDecode-$version.apk"
}
$tools = Get-ChildItem -Directory -LiteralPath (Join-Path $Sdk 'build-tools') |
    Where-Object { $_.Name -match '^\d+\.\d+\.\d+$' } |
    Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1
$signer = Join-Path $tools.FullName 'apksigner.bat'
$zipalign = Join-Path $tools.FullName 'zipalign.exe'
$unsigned = Join-Path $root 'app\build\outputs\apk\release\app-release-unsigned.apk'
if (!(Test-Path -LiteralPath $unsigned)) { throw 'Build :app:assembleRelease first.' }
$store = Join-Path $KeyDirectory 'layerdecode.p12'
$passFile = Join-Path $KeyDirectory 'store.pass'
New-Item -ItemType Directory -Path $KeyDirectory, (Split-Path -Parent $Output) -Force | Out-Null
if (!(Test-Path -LiteralPath $store)) {
    if (Test-Path -LiteralPath $passFile) { throw 'Existing password without keystore. Check the signing directory.' }
    # A unique, local update key. Do not ship either file with the APK or the source archive.
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $bytes = New-Object byte[] 32
        $random.GetBytes($bytes)
        [System.IO.File]::WriteAllText($passFile, [Convert]::ToBase64String($bytes), [System.Text.Encoding]::ASCII)
    } finally {
        $random.Dispose()
    }
    & keytool -genkeypair -storetype PKCS12 -keystore $store -storepass:file $passFile -alias layerdecode -keyalg RSA -keysize 3072 -validity 11000 -dname 'CN=LayerDecode'
    if ($LASTEXITCODE -ne 0) { throw 'Key generation failed.' }
}
if (!(Test-Path -LiteralPath $passFile)) { throw 'Missing password for the existing keystore.' }
& $zipalign -c -P 16 4 $unsigned
if ($LASTEXITCODE -ne 0) { throw 'Alignment verification failed.' }
& $signer sign --ks $store --ks-key-alias layerdecode --ks-pass "file:$passFile" --v4-signing-enabled false --out $Output $unsigned
if ($LASTEXITCODE -ne 0) { throw 'Signing failed.' }
& $signer verify --verbose --print-certs $Output
if ($LASTEXITCODE -ne 0) { throw 'Signature verification failed.' }
Get-FileHash -LiteralPath $Output -Algorithm SHA256
