# Downloads the libraries Lumen needs into .\libs (Media3 ExoPlayer and its runtime dependencies).
# Media3 comes from Google's Maven repository, Guava and failureaccess from Maven Central.
# Run once before build.ps1. The libs folder is not committed.
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$libs = Join-Path $PSScriptRoot "libs"
New-Item -ItemType Directory -Force $libs | Out-Null

$v = "1.4.1"
$g = "https://dl.google.com/dl/android/maven2"
$m = "https://repo1.maven.org/maven2"

# AARs: keep only classes.jar
foreach ($mod in "common", "exoplayer", "exoplayer-hls", "container", "datasource", "decoder", "extractor", "database") {
  $aar = Join-Path $libs "media3-$mod.aar"
  Invoke-WebRequest "$g/androidx/media3/media3-$mod/$v/media3-$mod-$v.aar" -OutFile $aar -UseBasicParsing
  $zip = [IO.Compression.ZipFile]::OpenRead($aar)
  try {
    $e = $zip.GetEntry("classes.jar")
    [IO.Compression.ZipFileExtensions]::ExtractToFile($e, (Join-Path $libs "media3-$mod.jar"), $true)
  } finally { $zip.Dispose() }
  Remove-Item $aar
}
$aar = Join-Path $libs "annotation-experimental.aar"
Invoke-WebRequest "$g/androidx/annotation/annotation-experimental/1.3.1/annotation-experimental-1.3.1.aar" -OutFile $aar -UseBasicParsing
$zip = [IO.Compression.ZipFile]::OpenRead($aar)
try { [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry("classes.jar"), (Join-Path $libs "annotation-experimental.jar"), $true) } finally { $zip.Dispose() }
Remove-Item $aar

# Plain jars
Invoke-WebRequest "$g/androidx/annotation/annotation/1.3.0/annotation-1.3.0.jar" -OutFile (Join-Path $libs "annotation.jar") -UseBasicParsing
Invoke-WebRequest "$m/com/google/guava/guava/33.0.0-android/guava-33.0.0-android.jar" -OutFile (Join-Path $libs "guava.jar") -UseBasicParsing
Invoke-WebRequest "$m/com/google/guava/failureaccess/1.0.2/failureaccess-1.0.2.jar" -OutFile (Join-Path $libs "failureaccess.jar") -UseBasicParsing
Get-ChildItem $libs | Select-Object Name, Length
