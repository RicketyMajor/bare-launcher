# Bare: build, install and grant everything adb can grant (SPEC 9.2). Re-run after every install:
# HyperOS resets autostart on each reinstall.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\setup-device.ps1 [-Serial 192.168.0.4:PORT] [-SkipBuild] [-DebugBuild]
param(
    [string]$Serial = $env:ANDROID_SERIAL,
    [switch]$SkipBuild,
    [switch]$DebugBuild
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$pkg = 'dev.ricketymajor.bare'
$listener = "$pkg/$pkg.avisos.AvisosService"
$adbExe = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr' }
$target = @()
if ($Serial) { $target = @('-s', $Serial) }

function Adb {
    & $adbExe @target @args
    if ($LASTEXITCODE -ne 0) { throw "adb $($args -join ' ') failed ($LASTEXITCODE)" }
}

$variant = if ($DebugBuild) { 'debug' } else { 'release' }
if (-not $SkipBuild) {
    $task = if ($DebugBuild) { 'assembleDebug' } else { 'assembleRelease' }
    & (Join-Path $root 'gradlew.bat') -p $root $task
    if ($LASTEXITCODE -ne 0) { throw 'build failed' }
}
$apk = Join-Path $root "app\build\outputs\apk\$variant\app-$variant.apk"

Write-Host 'instalando: acepta "Install via USB" en el teléfono (aparece ~10 s después)'
Adb install -r $apk
Adb shell appops set $pkg GET_USAGE_STATS allow  # usage line and [h:mm] in results
Adb shell cmd notification disallow_listener $listener
Adb shell cmd notification allow_listener $listener  # the toggle forces a rebind
Adb shell cmd package set-home-activity "$pkg/.home.HomeActivity"
if (-not $DebugBuild) { Adb shell cmd package compile -m speed -f $pkg }  # ADR-005
# HyperOS resets its own ops a few seconds after each install (seen 9 s later), so grant them last
Start-Sleep -Seconds 5
Adb shell appops set $pkg 10008 allow            # MIUI autostart
Adb shell appops set $pkg 10021 allow            # HyperOS background pop-ups: home on unlock (ADR-009)
Adb shell appops get $pkg 10008
Adb shell appops get $pkg 10021

Write-Host @'
listo. pasos manuales, una sola vez (SPEC 9.3):
  - ajustes › apps › bare › ahorro de batería: sin restricciones
  - recientes: bloquear bare con el candado
  - ajustes › apps › bare › otros permisos › abrir nuevas ventanas en segundo plano: siempre permitir (ADR-009; solo así persiste al reiniciar)
  - navegación del sistema: 3 botones
'@
