param([int]$VersionCode = 22, [string]$VersionName = '1.15.0')
$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot
$jdk = if (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) { $env:JAVA_HOME } else { (Get-ChildItem -LiteralPath (Join-Path $project 'tools\jdk') -Directory | Select-Object -First 1).FullName }
$java = Join-Path $jdk 'bin\java.exe'
$jarsigner = Join-Path $jdk 'bin\jarsigner.exe'
$sdk = if (-not [string]::IsNullOrWhiteSpace($env:ANDROID_SDK_ROOT)) { $env:ANDROID_SDK_ROOT } elseif (-not [string]::IsNullOrWhiteSpace($env:ANDROID_HOME)) { $env:ANDROID_HOME } else { Join-Path $project 'tools\android-sdk' }
$aapt2 = Join-Path $sdk 'build-tools\35.0.0\aapt2.exe'
$androidJar = Join-Path $sdk 'platforms\android-35\android.jar'
$bt = Join-Path $project 'tools\bundletool-all-1.18.2.jar'
$stage = Join-Path $project 'build-aab'
if (Test-Path -LiteralPath $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
New-Item -ItemType Directory -Force -Path $stage, "$stage\extracted", "$stage\base\manifest", "$stage\base\dex" | Out-Null
& $aapt2 compile --dir (Join-Path $project 'app\res') -o "$stage\res.zip"
if ($LASTEXITCODE -ne 0) { throw 'aapt2 proto resource compile failed' }
& $aapt2 link --proto-format -o "$stage\proto.apk" --manifest (Join-Path $project 'app\AndroidManifest.xml') -I $androidJar --min-sdk-version 26 --target-sdk-version 35 --version-code $VersionCode --version-name $VersionName --auto-add-overlay -A (Join-Path $project 'app\assets') "$stage\res.zip"
if ($LASTEXITCODE -ne 0) { throw 'aapt2 proto link failed' }
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::ExtractToDirectory("$stage\proto.apk", "$stage\extracted")
Copy-Item -LiteralPath "$stage\extracted\AndroidManifest.xml" -Destination "$stage\base\manifest\AndroidManifest.xml"
Copy-Item -LiteralPath "$stage\extracted\resources.pb" -Destination "$stage\base\resources.pb"
Copy-Item -LiteralPath "$stage\extracted\res" -Destination "$stage\base\res" -Recurse
Copy-Item -LiteralPath "$stage\extracted\assets" -Destination "$stage\base\assets" -Recurse
Copy-Item -LiteralPath (Join-Path $project 'build\dex\classes.dex') -Destination "$stage\base\dex\classes.dex"
$zip = "$stage\base.zip"
$arch = [System.IO.Compression.ZipFile]::Open($zip, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    Get-ChildItem -LiteralPath "$stage\base" -Recurse -File | ForEach-Object {
        $rel = $_.FullName.Substring("$stage\base".Length + 1).Replace('\', '/')
        $entry = $arch.CreateEntry($rel, [System.IO.Compression.CompressionLevel]::Optimal)
        $out = $entry.Open(); $input = [IO.File]::OpenRead($_.FullName)
        try { $input.CopyTo($out) } finally { $input.Dispose(); $out.Dispose() }
    }
} finally { $arch.Dispose() }
$unsigned = "$stage\ForOauth-unsigned.aab"
& $java -jar $bt build-bundle --modules="$zip" --output="$unsigned" --overwrite
if ($LASTEXITCODE -ne 0) { throw 'bundletool build-bundle failed' }
Copy-Item -LiteralPath $unsigned -Destination (Join-Path $project 'dist\ForOauth.aab') -Force
$localSigning = Join-Path $project 'signing\local-signing.ps1'
if (Test-Path -LiteralPath $localSigning) { . $localSigning }
$keystore = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_KEYSTORE_PATH)) { $env:FOROAUTH_KEYSTORE_PATH } elseif (Get-Variable -Name LocalKeystore -ErrorAction SilentlyContinue) { $LocalKeystore } else { Join-Path $project 'signing\upload-release.jks' }
$storePass = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_STORE_PASSWORD)) { $env:FOROAUTH_STORE_PASSWORD } elseif (Get-Variable -Name LocalStorePass -ErrorAction SilentlyContinue) { $LocalStorePass } else { '' }
$keyPass = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_KEY_PASSWORD)) { $env:FOROAUTH_KEY_PASSWORD } elseif (Get-Variable -Name LocalKeyPass -ErrorAction SilentlyContinue) { $LocalKeyPass } else { $storePass }
$alias = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_KEY_ALIAS)) { $env:FOROAUTH_KEY_ALIAS } elseif (Get-Variable -Name LocalAlias -ErrorAction SilentlyContinue) { $LocalAlias } else { 'upload' }
if ([string]::IsNullOrWhiteSpace($storePass)) { throw 'Signing credentials required. See README signing section.' }
& $jarsigner -keystore $keystore -storepass $storePass -keypass $keyPass -sigalg SHA256withRSA -digestalg SHA-256 (Join-Path $project 'dist\ForOauth.aab') $alias | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'jarsigner failed' }
& $jarsigner -verify (Join-Path $project 'dist\ForOauth.aab') | Select-Object -First 3










