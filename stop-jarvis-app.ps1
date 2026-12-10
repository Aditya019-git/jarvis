#Requires -Version 5.1
<#
.SYNOPSIS
    Cleanly stops Jarvis background services (dedicated ports 19080 and 19090).
    Never touches port 8080 so your other Spring Boot projects stay unaffected.
#>

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$logsDir = Join-Path $root "logs"

foreach ($pidFile in @("backend.pid", "worker.pid")) {
    $full = Join-Path $logsDir $pidFile
    if (Test-Path $full) {
        $procId = (Get-Content $full -ErrorAction SilentlyContinue | Select-Object -First 1)
        if ($procId -match '^\d+$') {
            Stop-Process -Id ([int]$procId) -Force -ErrorAction SilentlyContinue
        }
        Remove-Item $full -Force -ErrorAction SilentlyContinue
    }
}

# Also release dedicated Jarvis ports 19080 / 19090 if still listening
foreach ($port in @(19080, 19090)) {
    $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    foreach ($c in $conns) {
        if ($c.OwningProcess -gt 0) {
            Stop-Process -Id $c.OwningProcess -Force -ErrorAction SilentlyContinue
        }
    }
}

Write-Host "Jarvis background services (ports 19080 / 19090) stopped." -ForegroundColor Yellow
