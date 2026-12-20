# Construye el zip flashable de KernelSU a partir de ksu-module/
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$ksu = Join-Path $root 'ksu-module'
$prop = Get-Content (Join-Path $ksu 'module.prop')
$versionLine = $prop | Where-Object { $_ -match '^version=(.+)$' } | Select-Object -First 1
if (-not $versionLine) { throw 'version no encontrada en module.prop' }
$version = ($versionLine -replace '^version=', '').Trim()
$out = Join-Path $root "build\K70-Ace-Tuner-v$version.zip"
& python (Join-Path $root 'scripts\build-ksu-zip.py') $ksu $out
if ($LASTEXITCODE -ne 0) { throw 'build-ksu-zip fallo' }
Get-FileHash $out -Algorithm SHA256 | Select-Object Hash, Path
exit 0
