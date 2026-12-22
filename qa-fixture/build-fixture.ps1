[CmdletBinding()]
param(
    [string]$AndroidSdk = "D:\SDK",
    [string]$JdkHome = "D:\jdk\jdk21",
    [string]$KeystorePath = "",
    [string]$KeystorePass = "android",
    [string]$KeyPass = "android",
    [string]$KeyAlias = "androiddebugkey"
)

$ErrorActionPreference = "Stop"
$root = (Resolve-Path -LiteralPath $PSScriptRoot).Path
$manifest = Join-Path $root "AndroidManifest.xml"
$srcDir = Join-Path $root "src"
$buildDir = Join-Path $root "build"
$artifactsDir = Join-Path $root "artifacts"
$artifact = Join-Path $artifactsDir "TimePriceQaFixture.apk"

if (-not (Test-Path -LiteralPath (Join-Path $JdkHome "bin\javac.exe"))) {
    foreach ($candidate in @("D:\jdk\jdk21", "D:\Androidstudio\jbr", "C:\jdk-17.0.1")) {
        if (Test-Path -LiteralPath (Join-Path $candidate "bin\javac.exe")) {
            $JdkHome = $candidate
            break
        }
    }
}
$jdkBin = Join-Path $JdkHome "bin"
$javac = Join-Path $jdkBin "javac.exe"
$keytool = Join-Path $jdkBin "keytool.exe"
if (-not (Test-Path -LiteralPath $javac)) {
    throw "javac.exe not found under $JdkHome. Pass -JdkHome with a JDK 17+ installation."
}
if (-not (Test-Path -LiteralPath (Join-Path $AndroidSdk "platforms"))) {
    throw "Android SDK platforms not found under $AndroidSdk. Pass -AndroidSdk."
}

$androidJar = Join-Path $AndroidSdk "platforms\android-36\android.jar"
if (-not (Test-Path -LiteralPath $androidJar)) {
    $platform = Get-ChildItem -LiteralPath (Join-Path $AndroidSdk "platforms") -Directory |
        Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName "android.jar") } |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($null -eq $platform) { throw "No Android platform android.jar found under $AndroidSdk." }
    $androidJar = Join-Path $platform.FullName "android.jar"
}

$buildTools = $null
foreach ($version in @("36.1.0", "36.0.0", "35.0.0")) {
    $candidate = Join-Path $AndroidSdk "build-tools\$version"
    $required = @("aapt2.exe", "d8.bat", "zipalign.exe", "apksigner.bat")
    $complete = $true
    foreach ($tool in $required) {
        if (-not (Test-Path -LiteralPath (Join-Path $candidate $tool))) { $complete = $false }
    }
    if ($complete) {
        $buildTools = $candidate
        break
    }
}
if ($null -eq $buildTools) {
    throw "No usable Android build-tools directory with aapt2, d8, zipalign and apksigner was found."
}
$aapt2 = Join-Path $buildTools "aapt2.exe"
$d8 = Join-Path $buildTools "d8.bat"
$zipalign = Join-Path $buildTools "zipalign.exe"
$apksigner = Join-Path $buildTools "apksigner.bat"

$env:JAVA_HOME = $JdkHome
if (-not (($env:Path -split ";") -contains $jdkBin)) {
    $env:Path = $jdkBin + ";" + $env:Path
}

# Only ever remove the generated build directory directly under qa-fixture.
if (Test-Path -LiteralPath $buildDir) {
    $resolvedBuild = (Resolve-Path -LiteralPath $buildDir).Path
    $prefix = $root + [IO.Path]::DirectorySeparatorChar
    $item = Get-Item -LiteralPath $resolvedBuild -Force
    if (-not $resolvedBuild.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)) { throw "Refusing cleanup outside qa-fixture." }
    if (($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) { throw "Refusing cleanup of redirected build directory." }
    Remove-Item -LiteralPath $resolvedBuild -Recurse -Force
}
$classesDir = Join-Path $buildDir "classes"
$dexDir = Join-Path $buildDir "dex"
New-Item -ItemType Directory -Force -Path $classesDir, $dexDir, $artifactsDir | Out-Null

function Assert-Native([string]$step) {
    if ($LASTEXITCODE -ne 0) { throw "$step failed with exit code $LASTEXITCODE" }
}

Write-Output "[1/7] Compiling Java sources with $JdkHome"
[string[]]$sourceFiles = @(Get-ChildItem -LiteralPath $srcDir -Recurse -File -Filter "*.java" | ForEach-Object { $_.FullName })
if ($sourceFiles.Count -eq 0) { throw "No fixture Java sources found under $srcDir." }
& $javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath $androidJar -d $classesDir @sourceFiles
Assert-Native "javac"
$classFile = Join-Path $classesDir "com\timeprice\qa\fixture\MainActivity.class"
if (-not (Test-Path -LiteralPath $classFile)) { throw "Expected compiled MainActivity.class was not produced." }
$classesJar = Join-Path $buildDir "fixture-classes.jar"
& (Join-Path $jdkBin "jar.exe") cf $classesJar -C $classesDir .
Assert-Native "jar"

Write-Output "[2/7] Dexing"
& $d8 --release --lib $androidJar --min-api 26 --output $dexDir $classesJar
Assert-Native "d8"
$dexFile = Join-Path $dexDir "classes.dex"
if (-not (Test-Path -LiteralPath $dexFile)) { throw "d8 did not produce classes.dex." }

Write-Output "[3/7] Linking manifest into base APK"
$baseApk = Join-Path $buildDir "base.apk"
& $aapt2 link -o $baseApk --manifest $manifest -I $androidJar --min-sdk-version 26 --target-sdk-version 34 --version-code 1 --version-name 1.0
Assert-Native "aapt2 link"

Write-Output "[4/7] Packaging classes.dex"
$unsignedApk = Join-Path $buildDir "unsigned.apk"
Copy-Item -LiteralPath $baseApk -Destination $unsignedApk -Force
$zip = [IO.Compression.ZipFile]::Open($unsignedApk, [IO.Compression.ZipArchiveMode]::Update)
try {
    $entry = $zip.GetEntry("classes.dex")
    if ($null -ne $entry) { $entry.Delete() }
    [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
        $zip, $dexFile, "classes.dex", [IO.Compression.CompressionLevel]::Optimal)
} finally {
    $zip.Dispose()
}

Write-Output "[5/7] Aligning"
$alignedApk = Join-Path $buildDir "aligned.apk"
& $zipalign -f -p 4 $unsignedApk $alignedApk
Assert-Native "zipalign"

Write-Output "[6/7] Signing with a debug test certificate"
if ([string]::IsNullOrWhiteSpace($KeystorePath)) {
    $userDebugKeystore = Join-Path $env:USERPROFILE ".android\debug.keystore"
    if (Test-Path -LiteralPath $userDebugKeystore) {
        $KeystorePath = $userDebugKeystore
    } else {
        $signingDir = Join-Path $root ".signing"
        New-Item -ItemType Directory -Force -Path $signingDir | Out-Null
        $KeystorePath = Join-Path $signingDir "qa-fixture-debug.jks"
        if (-not (Test-Path -LiteralPath $KeystorePath)) {
            & $keytool -genkeypair -keyalg RSA -keysize 2048 -validity 3650 -keystore $KeystorePath -storepass $KeystorePass -keypass $KeyPass -alias $KeyAlias -dname "CN=TimePrice QA Fixture,O=TimePrice QA,C=CN" -noprompt
            Assert-Native "keytool"
        }
    }
}
if (-not (Test-Path -LiteralPath $KeystorePath)) { throw "Signing keystore not found: $KeystorePath" }
if (Test-Path -LiteralPath $artifact) { Remove-Item -LiteralPath $artifact -Force }
& $apksigner sign --ks $KeystorePath --ks-key-alias $KeyAlias --ks-pass ("pass:" + $KeystorePass) --key-pass ("pass:" + $KeyPass) --out $artifact $alignedApk
Assert-Native "apksigner sign"

Write-Output "[7/7] Verifying and recording artifact metadata"
$verifyLines = @(& $apksigner verify --verbose --print-certs $artifact 2>&1)
if ($LASTEXITCODE -ne 0) {
    $verifyLines | ForEach-Object { Write-Output $_ }
    throw "apksigner verify failed with exit code $LASTEXITCODE"
}
$verifyText = $verifyLines -join [Environment]::NewLine
[IO.File]::WriteAllText((Join-Path $artifactsDir "apksigner-verify.txt"), $verifyText + [Environment]::NewLine, [Text.UTF8Encoding]::new($false))

$badgingLines = @(& $aapt2 dump badging $artifact 2>&1)
Assert-Native "aapt2 dump badging"
$permissionLines = @(& $aapt2 dump permissions $artifact 2>&1)
Assert-Native "aapt2 dump permissions"
$badgingText = $badgingLines -join [Environment]::NewLine
$permissionText = $permissionLines -join [Environment]::NewLine
[IO.File]::WriteAllText((Join-Path $artifactsDir "aapt2-badging.txt"), $badgingText + [Environment]::NewLine, [Text.UTF8Encoding]::new($false))
[IO.File]::WriteAllText((Join-Path $artifactsDir "aapt2-permissions.txt"), $permissionText + [Environment]::NewLine, [Text.UTF8Encoding]::new($false))
if ($badgingText -notmatch "package: name='com\.timeprice\.qa\.fixture'") { throw "Unexpected package name in built APK." }
if ($permissionText -match "uses-permission:") { throw "Fixture unexpectedly requests a permission." }

$hash = (Get-FileHash -Algorithm SHA256 -LiteralPath $artifact).Hash.ToLowerInvariant()
$hashLine = $hash + "  TimePriceQaFixture.apk" + [Environment]::NewLine
[IO.File]::WriteAllText((Join-Path $artifactsDir "TimePriceQaFixture.sha256"), $hashLine, [Text.Encoding]::ASCII)
$file = Get-Item -LiteralPath $artifact
$info = @(
    "name=TimePriceQaFixture.apk",
    "package=com.timeprice.qa.fixture",
    "versionName=1.0",
    "versionCode=1",
    "minSdk=26",
    "targetSdk=34",
    "manifestPermissions=none",
    "sha256=$hash",
    "bytes=$($file.Length)",
    "builtUtc=$((Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ'))",
    "jdk=$JdkHome",
    "buildTools=$buildTools",
    "androidJar=$androidJar",
    "signerKeystore=$KeystorePath",
    "signerAlias=$KeyAlias"
)
[IO.File]::WriteAllLines((Join-Path $artifactsDir "build-info.txt"), [string[]]$info, [Text.UTF8Encoding]::new($false))
Write-Output "BUILT: $artifact"
Write-Output "PACKAGE: com.timeprice.qa.fixture"
Write-Output "SHA256: $hash"
Write-Output "BYTES: $($file.Length)"

