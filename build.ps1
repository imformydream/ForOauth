param([switch]$DebugSeed)
$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot

function Get-SingleChild([string]$parent, [string]$filter, [string]$what) {
    $items = @(Get-ChildItem -LiteralPath $parent -Directory -ErrorAction Stop | Where-Object { $_.Name -like $filter })
    if ($items.Count -lt 1) { throw "Missing $what under $parent" }
    return $items[0]
}

$sdk = if (-not [string]::IsNullOrWhiteSpace($env:ANDROID_SDK_ROOT)) { $env:ANDROID_SDK_ROOT } elseif (-not [string]::IsNullOrWhiteSpace($env:ANDROID_HOME)) { $env:ANDROID_HOME } else { Join-Path $project 'tools\android-sdk' }
if (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) { $jdk = Get-Item -LiteralPath $env:JAVA_HOME } else { $jdk = Get-SingleChild (Join-Path $project 'tools\jdk') 'jdk-*' 'JDK' }
$androidJar = Join-Path $sdk 'platforms\android-35\android.jar'
$buildTools = Join-Path $sdk 'build-tools\35.0.0'
if (-not (Test-Path -LiteralPath $androidJar)) { throw "Missing android.jar: $androidJar" }
if ($DebugSeed -and -not (Test-Path -LiteralPath (Join-Path $project 'app\src-debug'))) { throw 'Debug source set is not included in the public repository.' }

$env:JAVA_HOME = $jdk.FullName
$env:Path = "$($jdk.FullName)\bin;$buildTools;$env:Path"
$java = Join-Path $jdk.FullName 'bin\java.exe'
$javac = Join-Path $jdk.FullName 'bin\javac.exe'
$jar = Join-Path $jdk.FullName 'bin\jar.exe'
$keytool = Join-Path $jdk.FullName 'bin\keytool.exe'
$aapt2 = Join-Path $buildTools 'aapt2.exe'
$zipalign = Join-Path $buildTools 'zipalign.exe'
$d8 = Join-Path $buildTools 'd8.bat'
$apksigner = Join-Path $buildTools 'apksigner.bat'

$appDir = Join-Path $project 'app'
$pdfboxJar = Join-Path $project 'tools\pdfbox-android.jar'
if (-not (Test-Path -LiteralPath $pdfboxJar)) {
    New-Item -ItemType Directory -Force -Path (Join-Path $project 'tools') | Out-Null
    $aarPath = Join-Path $project 'tools\pdfbox-android-2.0.27.0.aar'
    $extractDir = Join-Path $project 'tools\pdfbox-aar'
    if (-not (Test-Path -LiteralPath $aarPath)) { Invoke-WebRequest -UseBasicParsing -Uri 'https://repo1.maven.org/maven2/com/tom-roush/pdfbox-android/2.0.27.0/pdfbox-android-2.0.27.0.aar' -OutFile $aarPath }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    if (-not (Test-Path -LiteralPath (Join-Path $extractDir 'classes.jar'))) { [System.IO.Compression.ZipFile]::ExtractToDirectory($aarPath, $extractDir) }
    Copy-Item -LiteralPath (Join-Path $extractDir 'classes.jar') -Destination $pdfboxJar -Force
}
$buildName = if ($DebugSeed) { 'build-debug' } else { 'build' }
$buildDir = [IO.Path]::GetFullPath((Join-Path $project $buildName))
$allowedBuildRoot = [IO.Path]::GetFullPath($project).TrimEnd('\') + '\' + $buildName
if (-not $buildDir.StartsWith($allowedBuildRoot, [StringComparison]::OrdinalIgnoreCase)) { throw "Unsafe build directory: $buildDir" }
if (Test-Path -LiteralPath $buildDir) {
    # Only the generated build directory under this project is removed.
    Remove-Item -LiteralPath $buildDir -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $buildDir, (Join-Path $buildDir 'gen'), (Join-Path $buildDir 'classes'), (Join-Path $buildDir 'dex') | Out-Null

$manifestPath = Join-Path $appDir 'AndroidManifest.xml'
if ($DebugSeed) {
    # Local verification only: this extra exported activity is never part of the release manifest or build.
    $manifestText = Get-Content -LiteralPath $manifestPath -Raw -Encoding UTF8
    $manifestText = $manifestText.Replace('android:name="ai.foroauth.mobile.ForOauthApp"', 'android:name="ai.foroauth.mobile.ForOauthApp" android:debuggable="true"')
    $marker = '    </application>'
    if (-not $manifestText.Contains($marker)) { throw 'Could not locate application end in manifest' }
    $manifestText = $manifestText.Replace($marker, '        <activity android:name="ai.foroauth.mobile.DebugSeedActivity" android:exported="true" />' + "`r`n" + $marker)
    $manifestPath = Join-Path $buildDir 'AndroidManifest.debug.xml'
    [IO.File]::WriteAllText($manifestPath, $manifestText, (New-Object System.Text.UTF8Encoding($false)))
}

Write-Host '[1/7] Compiling resources'
$resZip = Join-Path $buildDir 'resources.zip'
& $aapt2 compile --dir (Join-Path $appDir 'res') -o $resZip
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

Write-Host '[2/7] Linking manifest and resources'
$resApk = Join-Path $buildDir 'resources.apk'
& $aapt2 link -o $resApk --manifest $manifestPath -I $androidJar --java (Join-Path $buildDir 'gen') --min-sdk-version 26 --target-sdk-version 35 --version-code 127 --version-name 1.4.4 --auto-add-overlay -A (Join-Path $appDir 'assets') $resZip
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host '[3/7] Compiling Java'
$javaFiles = @(Get-ChildItem -LiteralPath (Join-Path $appDir 'src') -Recurse -File -Filter '*.java' | ForEach-Object { $_.FullName })
if ($DebugSeed) {
    $debugSources = Join-Path $appDir 'src-debug'
    if (-not (Test-Path -LiteralPath $debugSources)) { throw "Missing debug source directory: $debugSources" }
    $javaFiles += @(Get-ChildItem -LiteralPath $debugSources -Recurse -File -Filter '*.java' | ForEach-Object { $_.FullName })
}
$javaFiles += @(Get-ChildItem -LiteralPath (Join-Path $buildDir 'gen') -Recurse -File -Filter '*.java' | ForEach-Object { $_.FullName })
$argFile = Join-Path $buildDir 'javac-sources.txt'
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllLines($argFile, $javaFiles, $utf8NoBom)
& $javac -nowarn -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath $pdfboxJar -bootclasspath $androidJar -d (Join-Path $buildDir 'classes') "@$argFile" 2>$null
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host '[4/7] Dexing'
$classesJar = Join-Path $buildDir 'classes.jar'
& $jar cf $classesJar -C (Join-Path $buildDir 'classes') .
if ($LASTEXITCODE -ne 0) { throw 'jar failed' }
$dexDir = Join-Path $buildDir 'dex'
if ($DebugSeed) {
    & $d8 --release --lib $androidJar --min-api 26 --output $dexDir $classesJar $pdfboxJar
    if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }
} else {
    # Release builds go through R8 full-mode shrinking + obfuscation with mapping output retained for crash deobfuscation.
    $r8Jar = Join-Path $buildTools 'lib\d8.jar'
    $mappingDir = Join-Path $project 'dist\mapping'
    New-Item -ItemType Directory -Force -Path $mappingDir | Out-Null
    & $java -cp $r8Jar com.android.tools.r8.R8 --release --lib $androidJar --min-api 26 --pg-conf (Join-Path $project 'proguard-rules.pro') --pg-map-output (Join-Path $mappingDir 'mapping.txt') --output $dexDir $classesJar $pdfboxJar
    if ($LASTEXITCODE -ne 0) { throw 'R8 failed' }
}
if (-not (Test-Path -LiteralPath (Join-Path $dexDir 'classes.dex'))) { throw 'd8 produced no classes.dex' }

Write-Host '[5/7] Packaging and aligning'
$unsignedApk = Join-Path $buildDir 'unsigned.apk'
Copy-Item -LiteralPath $resApk -Destination $unsignedApk -Force
& $jar uf $unsignedApk -C $dexDir classes.dex
if ($LASTEXITCODE -ne 0) { throw 'Could not add classes.dex to APK' }
$alignedApk = Join-Path $buildDir 'aligned.apk'
& $zipalign -f -p 4 $unsignedApk $alignedApk
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

Write-Host '[6/7] Signing release APK'
$signingDir = Join-Path $project 'signing'
New-Item -ItemType Directory -Force -Path $signingDir, (Join-Path $project 'dist') | Out-Null
$localSigning = Join-Path $project 'signing\local-signing.ps1'
if (Test-Path -LiteralPath $localSigning) { . $localSigning }
$keystore = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_KEYSTORE_PATH)) { $env:FOROAUTH_KEYSTORE_PATH } elseif (Get-Variable -Name LocalKeystore -ErrorAction SilentlyContinue) { $LocalKeystore } else { Join-Path $signingDir 'upload-release.jks' }
$storePass = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_STORE_PASSWORD)) { $env:FOROAUTH_STORE_PASSWORD } elseif (Get-Variable -Name LocalStorePass -ErrorAction SilentlyContinue) { $LocalStorePass } else { '' }
$keyPass = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_KEY_PASSWORD)) { $env:FOROAUTH_KEY_PASSWORD } elseif (Get-Variable -Name LocalKeyPass -ErrorAction SilentlyContinue) { $LocalKeyPass } else { $storePass }
$alias = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_KEY_ALIAS)) { $env:FOROAUTH_KEY_ALIAS } elseif (Get-Variable -Name LocalAlias -ErrorAction SilentlyContinue) { $LocalAlias } else { 'upload' }
$dname = if (-not [string]::IsNullOrWhiteSpace($env:FOROAUTH_DNAME)) { $env:FOROAUTH_DNAME } else { 'CN=ForOauth Open Source, OU=Community, O=ForOauth, C=KR' }
if ([string]::IsNullOrWhiteSpace($storePass)) { throw 'Signing credentials required: set FOROAUTH_KEYSTORE_PATH, FOROAUTH_STORE_PASSWORD, FOROAUTH_KEY_ALIAS (and optional FOROAUTH_KEY_PASSWORD) or provide untracked signing/local-signing.ps1.' }
if (-not (Test-Path -LiteralPath $keystore)) {
    $oldPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & $keytool -genkeypair -noprompt -keystore $keystore -storepass $storePass -keypass $keyPass -alias $alias -keyalg RSA -keysize 2048 -validity 10000 -dname $dname 2>&1 | Out-Null
    $keytoolExit = $LASTEXITCODE
    $ErrorActionPreference = $oldPreference
    if ($keytoolExit -ne 0) { throw 'keytool failed' }
}
$outDir = if ($DebugSeed) { $buildDir } else { Join-Path $project 'dist' }
$outApk = Join-Path $outDir ($(if ($DebugSeed) { 'ForOauth-debug-test.apk' } else { 'ForOauth.apk' }))
& $apksigner sign --ks $keystore --ks-key-alias $alias --ks-pass "pass:$storePass" --key-pass "pass:$keyPass" --out $outApk $alignedApk
if ($LASTEXITCODE -ne 0) { throw 'apksigner sign failed' }

Write-Host '[7/7] Verifying'
& $apksigner verify --verbose --print-certs $outApk | Select-Object -First 18
if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed' }
$apk = Get-Item -LiteralPath $outApk
$hash = Get-FileHash -LiteralPath $outApk -Algorithm SHA256
Write-Host ("APK: {0} ({1:N0} bytes)" -f $apk.FullName, $apk.Length)
Write-Host ("SHA-256: {0}" -f $hash.Hash.ToLowerInvariant())










