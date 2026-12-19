# Builds lumen.apk with the Android SDK command-line tools (no Gradle, no third-party libraries).
# Needs a JDK on PATH and an Android SDK with platform android-28 and build-tools 35.0.0.
# SDK location: -Sdk <path>, or the ANDROID_HOME environment variable.
# This is the Gradle-free alternative on Windows; ".\gradlew assembleDebug" is the main build.
param([string]$Sdk = $env:ANDROID_HOME)
$ErrorActionPreference = "Continue"
if (-not $Sdk) { throw "Set ANDROID_HOME or pass -Sdk <path to the Android SDK>." }
function Check($what) { if ($LASTEXITCODE -ne 0) { throw "$what failed ($LASTEXITCODE)" } }
$here = $PSScriptRoot
$bt   = Join-Path $Sdk "build-tools\35.0.0"
$jar  = Join-Path $Sdk "platforms\android-28\android.jar"
$out  = Join-Path $here "build"
$ks   = Join-Path $here "debug.keystore"
$libs = @(Get-ChildItem (Join-Path $here "libs") -Filter *.jar -ErrorAction SilentlyContinue | ForEach-Object FullName)
if ($libs.Count -eq 0) { throw "No libraries found. Run fetch-libs.ps1 first." }

Remove-Item $out -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "$out\gen", "$out\classes" | Out-Null

if (-not (Test-Path $ks)) {
  keytool -genkeypair -keystore $ks -storepass android -keypass android -alias debug `
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US" | Out-Null
}

& "$bt\aapt2.exe" compile --dir "$here\res" -o "$out\res.zip"
Check "aapt2 compile"
# Gradle takes the package name from build.gradle; aapt2 needs it in the manifest.
$manifest = "$out\AndroidManifest.xml"
$xml = Get-Content "$here\AndroidManifest.xml" -Raw -Encoding UTF8
[IO.File]::WriteAllText($manifest, ($xml -replace '<manifest ', '<manifest package="app.lumentv" '))
& "$bt\aapt2.exe" link -o "$out\base.apk" -I $jar --manifest $manifest `
  --min-sdk-version 26 --target-sdk-version 28 --java "$out\gen" -A "$here\assets" "$out\res.zip"
Check "aapt2 link"

$srcs = @(Get-ChildItem "$here\src", "$out\gen" -Recurse -Filter *.java | ForEach-Object FullName)
javac --release 8 -nowarn -cp (@($jar) + $libs -join ";") -d "$out\classes" $srcs
Check "javac"
$classes = @(Get-ChildItem "$out\classes" -Recurse -Filter *.class | ForEach-Object FullName)
& "$bt\d8.bat" --lib $jar --min-api 26 --output $out $classes $libs
Check "d8"

Push-Location $out
jar uf base.apk (Get-ChildItem $out -Filter classes*.dex | ForEach-Object Name)
Pop-Location
& "$bt\zipalign.exe" -f 4 "$out\base.apk" "$out\aligned.apk"
& "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:android --out "$here\lumen.apk" "$out\aligned.apk"
Check "apksigner"
Get-Item "$here\lumen.apk" | Select-Object Name, Length
