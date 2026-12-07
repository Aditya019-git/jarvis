# Start Jarvis (Backend + Playwright Worker + React Frontend) locally on Windows
Write-Host "Starting Jarvis — AI Job Apply Agent..." -ForegroundColor Cyan

$root = Split-Path -Parent $MyInvocation.MyCommand.Path

# Keep Playwright browsers inside the project directory (e.g. on D: drive)
if (-not $env:PLAYWRIGHT_BROWSERS_PATH) {
    $env:PLAYWRIGHT_BROWSERS_PATH = Join-Path $root ".playwright-browsers"
}

# Load .env if present
$envFile = Join-Path $root ".env"
if (Test-Path $envFile) {
    Get-Content $envFile | ForEach-Object {
        if ($_ -match '^\s*([^#][^=]+)=(.*)$') {
            [System.Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), "Process")
        }
    }
}

Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\jarvis-backend'; mvn spring-boot:run" -WindowStyle Normal
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\jarvis-worker'; npm run dev" -WindowStyle Normal
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\jarvis-frontend'; npm run dev" -WindowStyle Normal

Write-Host "Jarvis services launched:" -ForegroundColor Green
Write-Host "  Frontend : http://localhost:5173"
Write-Host "  Backend  : http://localhost:8080  (Swagger: http://localhost:8080/swagger-ui.html)"
Write-Host "  Worker   : http://localhost:8090/health"
