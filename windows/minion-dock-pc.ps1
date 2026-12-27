#Requires -Version 5.1
<#
.SYNOPSIS
  Companion ligero de Minion Dock para Windows.
  Expone GET /ping en el puerto 18492 y configura adb reverse cuando detecta el telefono.
#>
[CmdletBinding()]
param(
    [int]$Port = 18492,
    [int]$AdbPollSeconds = 5
)

$ErrorActionPreference = "Continue"
$script:Awake = $true
$script:State = "awake"

function Write-Log([string]$Message) {
    $line = "{0:yyyy-MM-dd HH:mm:ss} {1}" -f (Get-Date), $Message
    $logDir = Join-Path $env:LOCALAPPDATA "MinionDock"
    if (-not (Test-Path $logDir)) {
        New-Item -ItemType Directory -Path $logDir | Out-Null
    }
    Add-Content -Path (Join-Path $logDir "pc.log") -Value $line
}

function Get-AdbPath {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $candidates = @(
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
        "$env:USERPROFILE\AppData\Local\Android\Sdk\platform-tools\adb.exe",
        "C:\Android\platform-tools\adb.exe"
    )
    foreach ($path in $candidates) {
        if (Test-Path $path) { return $path }
    }
    return $null
}

function Update-AdbReverse {
    $adb = Get-AdbPath
    if (-not $adb) { return }
    try {
        $devices = & $adb devices 2>$null
        $serials = @()
        foreach ($line in $devices) {
            if ($line -match "^(\S+)\s+device$") {
                $serials += $Matches[1]
            }
        }
        foreach ($serial in $serials) {
            & $adb -s $serial reverse "tcp:$Port" "tcp:$Port" | Out-Null
        }
    } catch {
        Write-Log "adb reverse fallo: $($_.Exception.Message)"
    }
}

function Get-PingBody {
    $payload = @{
        ok    = $true
        awake = [bool]$script:Awake
        state = [string]$script:State
        port  = $Port
    }
    return ($payload | ConvertTo-Json -Compress)
}

try {
    Add-Type -AssemblyName System.Windows.Forms | Out-Null
    $powerHandler = {
        $mode = $_.Mode
        if ($mode -eq [Microsoft.Win32.PowerModes]::Suspend) {
            $script:Awake = $false
            $script:State = "suspending"
            Write-Log "Windows entra en suspension"
        } elseif ($mode -eq [Microsoft.Win32.PowerModes]::Resume) {
            $script:Awake = $true
            $script:State = "awake"
            Write-Log "Windows reanudado"
        }
    }
    [Microsoft.Win32.SystemEvents]::add_PowerModeChanged($powerHandler)
} catch {
    Write-Log "No se pudieron registrar eventos de energia: $($_.Exception.Message)"
}

$listener = [System.Net.HttpListener]::new()
$prefix = "http://127.0.0.1:$Port/"
$listener.Prefixes.Add($prefix)
try {
    $listener.Prefixes.Add("http://+:$Port/")
} catch {
}

try {
    $listener.Start()
} catch {
    $listener = [System.Net.HttpListener]::new()
    $listener.Prefixes.Add($prefix)
    $listener.Start()
}

Write-Log "Minion Dock PC escuchando en $prefix"
Update-AdbReverse

$nextAdb = [datetime]::UtcNow
while ($listener.IsListening) {
    if ([datetime]::UtcNow -ge $nextAdb) {
        Update-AdbReverse
        $nextAdb = [datetime]::UtcNow.AddSeconds($AdbPollSeconds)
    }

    $pending = $listener.BeginGetContext($null, $null)
    $waited = 0
    while (-not $pending.IsCompleted -and $waited -lt 1000) {
        Start-Sleep -Milliseconds 100
        $waited += 100
        if ([datetime]::UtcNow -ge $nextAdb) { break }
    }
    if (-not $pending.IsCompleted) { continue }

    $context = $listener.EndGetContext($pending)
    $request = $context.Request
    $response = $context.Response
    try {
        $path = $request.Url.AbsolutePath.TrimEnd("/").ToLowerInvariant()
        if ($path -eq "/ping" -or $path -eq "") {
            $bytes = [System.Text.Encoding]::UTF8.GetBytes((Get-PingBody))
            $response.StatusCode = 200
            $response.ContentType = "application/json; charset=utf-8"
            $response.Headers.Add("Cache-Control", "no-store")
            $response.OutputStream.Write($bytes, 0, $bytes.Length)
        } else {
            $response.StatusCode = 404
        }
    } catch {
        $response.StatusCode = 500
    } finally {
        $response.OutputStream.Close()
    }
}
