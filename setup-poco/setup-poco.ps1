#Requires -Version 5.1
<#
.SYNOPSIS
  Configuracion post-desbloqueo del POCO X4 Pro 5G para Minion Dock.
  Ejecutar el domingo 3 de enero despues de Mi Unlock + Magisk.
#>
[CmdletBinding()]
param(
    [string]$ApkPath = "",
    [switch]$SkipBloatware
)

$ErrorActionPreference = "Stop"

function Get-Adb {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "adb no esta en PATH. Instala platform-tools y vuelve a ejecutar."
}

function Invoke-Adb {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$AdbArgs)
    & $script:Adb @AdbArgs
    if ($LASTEXITCODE -ne 0) {
        throw "adb $($AdbArgs -join ' ') fallo con codigo $LASTEXITCODE"
    }
}

$Adb = Get-Adb
$devices = & $Adb devices
if (-not ($devices | Select-String -Pattern "\tdevice$")) {
    throw "No hay ningun telefono autorizado por ADB. Activa depuracion USB y acepta la huella RSA."
}

if (-not $ApkPath) {
    $candidates = @(
        (Join-Path $PSScriptRoot "..\android\app\build\outputs\apk\debug\app-debug.apk"),
        (Join-Path $PSScriptRoot "..\minion-dock-debug.apk"),
        (Join-Path (Get-Location) "minion-dock-debug.apk")
    )
    $ApkPath = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $ApkPath -or -not (Test-Path $ApkPath)) {
    throw "No encuentro el APK. Compilalo con GitHub Actions (artifact minion-dock-debug.apk) o pasa -ApkPath."
}

Write-Host "Instalando $ApkPath"
Invoke-Adb install -r $ApkPath

$pkg = "com.miniondock"
Write-Host "Concediendo permisos por ADB"
$grants = @(
    "android.permission.POST_NOTIFICATIONS"
)
foreach ($perm in $grants) {
    & $Adb shell pm grant $pkg $perm 2>$null
}

Invoke-Adb shell dumpsys deviceidle whitelist "+$pkg"
Invoke-Adb shell cmd appops set $pkg SYSTEM_ALERT_WINDOW allow
Invoke-Adb shell settings put secure enabled_accessibility_services "$pkg/$pkg.service.ReturnToMinionAccessibilityService"
Invoke-Adb shell settings put secure accessibility_enabled 1
Invoke-Adb shell settings put global stay_on_while_plugged_in 7

Write-Host "Configurando limite de carga ACC al 80%"
$acc = & $Adb shell "su -c 'command -v acc'" 2>$null
if ($acc) {
    Invoke-Adb shell "su -c 'acc 80 75'"
    Invoke-Adb shell "su -c 'acc -s prioritizeBattIdleMode=true'"
} else {
    Write-Warning "ACC no esta instalado todavia. Instala Advanced Charging Controller en Magisk y ejecuta: acc 80 75 ; acc -s prioritizeBattIdleMode=true"
}

if (-not $SkipBloatware) {
    Write-Host "Desactivando bloatware MIUI 14 de la lista segura (reversible con pm enable)"
    $packages = @(
        "com.miui.analytics",
        "com.miui.msa.global",
        "com.xiaomi.mipicks",
        "com.xiaomi.glgm",
        "com.miui.bugreport",
        "com.miui.yellowpage",
        "com.miui.hybrid",
        "com.miui.hybrid.accessory",
        "com.miui.videoplayer",
        "com.miui.player",
        "com.xiaomi.midrop",
        "com.facebook.services",
        "com.facebook.system",
        "com.facebook.appmanager",
        "com.netflix.partner.activation",
        "com.google.android.apps.tachyon",
        "com.miui.android.fashiongallery",
        "com.miui.cleanmaster",
        "com.xiaomi.joyose"
    )
    foreach ($bloat in $packages) {
        & $Adb shell pm disable-user --user 0 $bloat 2>$null | Out-Null
    }
}

Invoke-Adb reverse tcp:18492 tcp:18492
Write-Host "Listo. Abre Minion Dock en el POCO, elige Grok Bot en ajustes (pulsacion larga en la esquina) y deja el companion de Windows en marcha."
