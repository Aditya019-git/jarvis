#Requires -Version 5.1
<#
.SYNOPSIS
    Starts Jarvis Backend (with bundled React UI on http://localhost:19080) and
    Playwright Worker (http://localhost:19090) silently in the background with zero terminal windows.
    Dedicated ports 19080 / 19090 keep 8080, 5173, and 3000 completely free for other dev projects.
#>

$ErrorActionPreference = "SilentlyContinue"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$logsDir = Join-Path $root "logs"
if (-not (Test-Path $logsDir)) { New-Item -ItemType Directory -Path $logsDir -Force | Out-Null }

$appPort = 19080
$workerPort = 19090

# Keep Playwright browsers inside the project directory
if (-not $env:PLAYWRIGHT_BROWSERS_PATH) {
    $env:PLAYWRIGHT_BROWSERS_PATH = Join-Path $root ".playwright-browsers"
}

# Load .env (GEMINI_API_KEY, JARVIS_OWNER_EMAIL, etc.)
$envFile = Join-Path $root ".env"
if (Test-Path $envFile) {
    Get-Content $envFile | ForEach-Object {
        if ($_ -match '^\s*([^#][^=]+)=(.*)$') {
            $k = $matches[1].Trim()
            $v = $matches[2].Trim()
            [System.Environment]::SetEnvironmentVariable($k, $v, "Process")
        }
    }
}

# Always use local dev profile & dedicated desktop app ports (leaves 8080 free!)
if (-not $env:SPRING_PROFILES_ACTIVE) {
    $env:SPRING_PROFILES_ACTIVE = "dev"
}
$env:PORT = "$appPort"
$env:SERVER_PORT = "$appPort"
$env:WORKER_PORT = "$workerPort"
$env:JARVIS_WORKER_URL = "http://localhost:$workerPort"
$env:JARVIS_FRONTEND_URL = "http://localhost:$appPort,http://localhost:5173"
$env:GOOGLE_REDIRECT_URI = "http://localhost:$appPort/api/email/accounts/gmail/callback"

function Test-UrlUp([string]$url) {
    try {
        $resp = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 2
        return ($resp.StatusCode -ge 200 -and $resp.StatusCode -lt 400)
    } catch {
        return $false
    }
}

# 1. Start Playwright Worker (port 19090) if built and not already running
$workerDir = Join-Path $root "jarvis-worker"
$workerEntry = Join-Path $workerDir "dist\server.js"
if ((Test-Path $workerEntry) -and -not (Test-UrlUp "http://localhost:$workerPort/health")) {
    $workerOut = Join-Path $logsDir "worker.log"
    $workerErr = Join-Path $logsDir "worker-error.log"
    $prevPort = $env:PORT
    $env:PORT = "$workerPort"
    $wProc = Start-Process -FilePath "node" `
        -ArgumentList "`"$workerEntry`"" `
        -WorkingDirectory $workerDir `
        -WindowStyle Hidden `
        -RedirectStandardOutput $workerOut `
        -RedirectStandardError $workerErr `
        -PassThru
    $env:PORT = $prevPort
    if ($wProc) {
        Set-Content -Path (Join-Path $logsDir "worker.pid") -Value $wProc.Id
    }
}

# 2. Start Spring Boot Backend + Bundled React UI (port 19080) if not already running
$backendDir = Join-Path $root "jarvis-backend"
$jarFile = Get-ChildItem -Path (Join-Path $backendDir "target") -Filter "jarvis-backend-*.jar" -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notlike "*.original" } |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1

if ($jarFile -and -not (Test-UrlUp "http://localhost:$appPort/actuator/health")) {
    $distPath = (Join-Path $root "jarvis-frontend\dist").Replace("\", "/") + "/"
    $staticArg = "--spring.web.resources.static-locations=file:///$distPath,classpath:/static/"
    $portArg = "--server.port=$appPort"
    $workerArg = "--jarvis.worker.url=http://localhost:$workerPort"
    $backendOut = Join-Path $logsDir "backend.log"
    $backendErr = Join-Path $logsDir "backend-error.log"

    $bProc = Start-Process -FilePath "java" `
        -ArgumentList "-Djava.awt.headless=true", "-Xmx512m", "-jar", "`"$($jarFile.FullName)`"", "`"$portArg`"", "`"$workerArg`"", "`"$staticArg`"" `
        -WorkingDirectory $backendDir `
        -WindowStyle Hidden `
        -RedirectStandardOutput $backendOut `
        -RedirectStandardError $backendErr `
        -PassThru
    if ($bProc) {
        Set-Content -Path (Join-Path $logsDir "backend.pid") -Value $bProc.Id
    }
}
