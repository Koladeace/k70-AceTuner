# Construye K70Tuner-lsposed.apk (Java 8, sin Gradle/AndroidX)
# Requiere: Android SDK build-tools 36.0.0, platform android-36, JDK 21, Python, keystore debug.
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$bt = Join-Path $sdk 'build-tools\36.0.0'
$platform = Join-Path $sdk 'platforms\android-36\android.jar'
$keystore = Join-Path $env:USERPROFILE '.android\debug.keystore'
$xposedJar = Get-ChildItem (Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1\de.robv.android.xposed\api') -Recurse -Filter *.jar -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
$app = Join-Path $root 'lsposed-app'
$out = Join-Path $root 'build\apk'

if (-not (Test-Path $platform)) { throw "No se encontro $platform" }
if (-not (Test-Path $keystore)) { throw "No se encontro $keystore" }
if (-not $xposedJar) { throw 'No se encontro el jar de la API Xposed 82 en la cache de Gradle' }

$manifestText = Get-Content (Join-Path $app 'AndroidManifest.xml') -Raw
if ($manifestText -notmatch 'android:versionName="([^"]+)"') { throw 'versionName no encontrado en AndroidManifest.xml' }
$versionName = $Matches[1]

Remove-Item $out -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $out, (Join-Path $out 'classes'), (Join-Path $out 'dex'), (Join-Path $out 'gen') | Out-Null

Write-Host '== aapt2 compile =='
& (Join-Path $bt 'aapt2.exe') compile --dir (Join-Path $app 'res') -o (Join-Path $out 'res.zip')
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile fallo' }

Write-Host '== aapt2 link =='
& (Join-Path $bt 'aapt2.exe') link -o (Join-Path $out 'base.apk') -I $platform --manifest (Join-Path $app 'AndroidManifest.xml') -R (Join-Path $out 'res.zip') --java (Join-Path $out 'gen') -A (Join-Path $app 'assets') --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link fallo' }

Write-Host '== javac =='
$javaFiles = @()
$javaFiles += Get-ChildItem (Join-Path $app 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$javaFiles += Get-ChildItem (Join-Path $out 'gen') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$javacArgs = @('-encoding', 'UTF-8', '-source', '8', '-target', '8', '-classpath', "$platform;$xposedJar", '-d', (Join-Path $out 'classes')) + $javaFiles
& javac @javacArgs
if ($LASTEXITCODE -ne 0) { throw 'javac fallo' }

Write-Host '== d8 =='
$classesDir = Join-Path $out 'classes'
$classesJar = Join-Path $out 'classes.jar'
& jar cf $classesJar -C $classesDir .
if ($LASTEXITCODE -ne 0) { throw 'jar fallo' }
$d8Args = @('--lib', $platform, '--min-api', '26', '--output', (Join-Path $out 'dex'), $classesJar)
& (Join-Path $bt 'd8.bat') @d8Args
if ($LASTEXITCODE -ne 0) { throw 'd8 fallo' }

Write-Host '== adddex / zipalign / apksigner =='
& python (Join-Path $root 'scripts\adddex.py') (Join-Path $out 'base.apk') (Join-Path $out 'dex\classes.dex') (Join-Path $out 'unaligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'adddex fallo' }

& (Join-Path $bt 'zipalign.exe') -p -f 4 (Join-Path $out 'unaligned.apk') (Join-Path $out 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'zipalign fallo' }

& (Join-Path $bt 'apksigner.bat') sign --ks $keystore --ks-pass pass:android --key-pass pass:android --out (Join-Path $out 'K70Tuner-lsposed.apk') (Join-Path $out 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'apksigner fallo' }

& (Join-Path $bt 'apksigner.bat') verify --print-certs (Join-Path $out 'K70Tuner-lsposed.apk')
if ($LASTEXITCODE -ne 0) { throw 'apksigner verify fallo' }

$releaseApk = Join-Path $root "build\K70Tuner-v$versionName.apk"
Copy-Item (Join-Path $out 'K70Tuner-lsposed.apk') $releaseApk -Force
Write-Host "OK: $releaseApk"
Get-FileHash $releaseApk -Algorithm SHA256 | Select-Object Hash, Path
exit 0
