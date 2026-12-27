#Requires -Version 5.1
$ErrorActionPreference = "Stop"

$scriptPath = Join-Path $PSScriptRoot "minion-dock-pc.ps1"
if (-not (Test-Path $scriptPath)) {
    throw "No se encuentra minion-dock-pc.ps1 junto a este instalador."
}

$taskName = "MinionDockPC"
$arg = "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$scriptPath`""
$action = New-ScheduledTaskAction -Execute "powershell.exe" -Argument $arg
$trigger = New-ScheduledTaskTrigger -AtLogOn
$settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -StartWhenAvailable
$principal = New-ScheduledTaskPrincipal -UserId $env:USERNAME -LogonType Interactive -RunLevel Limited

Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Settings $settings -Principal $principal -Force | Out-Null
Start-ScheduledTask -TaskName $taskName
Write-Host "Minion Dock PC quedara en segundo plano al iniciar sesion (tarea $taskName)."
