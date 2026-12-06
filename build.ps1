param(
    [string]$Platform,
    [string]$BuildTools,
    [string]$Jdk = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'

function Run-Tool {
    param([string]$Tool, [string[]]$ToolArguments)
    & $Tool @ToolArguments
    if ($LASTEXITCODE -ne 0) { throw "$Tool exited with code $LASTEXITCODE" }
}

$source = Join-Path $PSScriptRoot 'app/src/main'
$manifestPath = Join-Path $source 'AndroidManifest.xml'
[xml]$manifest = Get-Content -LiteralPath $manifestPath -Raw
$androidNamespace = 'http://schemas.android.com/apk/res/android'
$versionName = $manifest.DocumentElement.GetAttribute('versionName', $androidNamespace)
if ($versionName -notmatch '^[0-9][0-9A-Za-z._-]*$') {
    throw 'AndroidManifest.xml must declare an android:versionName suitable for an APK filename.'
}
$usesSdk = $manifest.SelectSingleNode('/manifest/uses-sdk')
$minSdkVersion = if ($null -ne $usesSdk) {
    $usesSdk.GetAttribute('minSdkVersion', $androidNamespace)
}
if ($minSdkVersion -notmatch '^[1-9][0-9]*$') {
    throw 'AndroidManifest.xml must declare a numeric android:minSdkVersion.'
}
$build = Join-Path $PSScriptRoot 'build'
$signing = Join-Path $PSScriptRoot '.signing'
$sdkRoot = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $env:ANDROID_SDK_ROOT }
if (!$Platform) {
    $Platform = if ($sdkRoot) { Join-Path $sdkRoot 'platforms/android-35' }
        else { Join-Path $PSScriptRoot '.tools/platform/android-35' }
}
if (!$BuildTools) {
    $BuildTools = if ($sdkRoot) { Join-Path $sdkRoot 'build-tools/35.0.0' }
        else { Join-Path $PSScriptRoot '.tools/build-tools/android-15' }
}
$androidJar = Join-Path $Platform 'android.jar'
$aapt2 = Join-Path $BuildTools 'aapt2.exe'
$zipalign = Join-Path $BuildTools 'zipalign.exe'
$java = 'java.exe'
$javac = 'javac.exe'
$keytool = 'keytool.exe'
if ($Jdk) {
    $java = Join-Path $Jdk 'bin/java.exe'
    $javac = Join-Path $Jdk 'bin/javac.exe'
    $keytool = Join-Path $Jdk 'bin/keytool.exe'
}

$work = Join-Path $build ([Guid]::NewGuid().ToString('N'))
$generated = Join-Path $work 'generated'
$classes = Join-Path $work 'classes'
$dex = Join-Path $work 'dex'
$null = New-Item -ItemType Directory -Force -Path $generated, $classes, $dex, $signing

$compiledResources = Join-Path $work 'resources.zip'
$unsigned = Join-Path $work 'unsigned.apk'
$aligned = Join-Path $work 'aligned.apk'
$apk = Join-Path $work 'Sakura-TV.apk'
$keystore = Join-Path $signing 'sakura-local.jks'
$javacArguments = @(
    '--release', '8', '-encoding', 'UTF-8', '-classpath', $androidJar, '-d', $classes
)

Run-Tool $aapt2 @('compile', '--dir', (Join-Path $source 'res'), '-o', $compiledResources)
Run-Tool $aapt2 @('link', '-o', $unsigned, '-I', $androidJar,
    '--manifest', $manifestPath, '--java', $generated, $compiledResources)
$sources = @(Get-ChildItem -LiteralPath (Join-Path $source 'java'), $generated -Recurse -Filter '*.java' |
    ForEach-Object FullName)
Run-Tool $javac ($javacArguments + $sources)

$bytecode = @(Get-ChildItem -LiteralPath $classes -Recurse -Filter '*.class' | ForEach-Object FullName)
Run-Tool $java (@('-cp', (Join-Path $BuildTools 'lib/d8.jar'), 'com.android.tools.r8.D8',
    '--release', '--lib', $androidJar, '--min-api', $minSdkVersion, '--output', $dex) + $bytecode)

Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::Open($unsigned, 'Update')
try {
    $null = [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
        $archive, (Join-Path $dex 'classes.dex'), 'classes.dex',
        [System.IO.Compression.CompressionLevel]::Optimal)
} finally {
    $archive.Dispose()
}

$signer = Join-Path $BuildTools 'lib/apksigner.jar'
Run-Tool $zipalign @('-f', '4', $unsigned, $aligned)
$promptForPassword = [string]::IsNullOrEmpty($env:SAKURA_SIGNING_PASSWORD)
try {
    if ($promptForPassword) {
        $password = Read-Host 'Signing key password' -AsSecureString
        $env:SAKURA_SIGNING_PASSWORD = [System.Net.NetworkCredential]::new('', $password).Password
    }

    if (!(Test-Path -LiteralPath $keystore)) {
        Run-Tool $keytool @('-genkeypair', '-keystore', $keystore, '-storetype', 'JKS',
            '-storepass:env', 'SAKURA_SIGNING_PASSWORD', '-keypass:env', 'SAKURA_SIGNING_PASSWORD',
            '-alias', 'sakura', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000',
            '-dname', 'CN=Sakura TV')
    }
    Run-Tool $java @('-jar', $signer, 'sign', '--ks', $keystore, '--ks-key-alias', 'sakura',
        '--ks-pass', 'env:SAKURA_SIGNING_PASSWORD', '--key-pass', 'env:SAKURA_SIGNING_PASSWORD',
        '--v4-signing-enabled', 'false', '--out', $apk, $aligned)
} finally {
    if ($promptForPassword) { Remove-Item Env:SAKURA_SIGNING_PASSWORD -ErrorAction SilentlyContinue }
}
Run-Tool $java @('-jar', $signer, 'verify', '--verbose', $apk)

$output = Join-Path $build "Sakura-TV-$versionName.apk"
Copy-Item -LiteralPath $apk -Destination (Join-Path $build 'Sakura-TV.apk') -Force
Copy-Item -LiteralPath $apk -Destination $output -Force
Get-Item -LiteralPath $output | Select-Object FullName, Length
