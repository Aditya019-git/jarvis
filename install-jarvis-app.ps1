#Requires -Version 5.1
<#
.SYNOPSIS
    One-click installer that turns Jarvis into an always-ready local Windows Desktop App:
    1. Builds frontend (dist/), worker (dist/), and backend (.jar) once.
    2. Registers silent background auto-start on Windows login (zero terminal windows!).
    3. Creates 'Jarvis' Desktop & Start Menu shortcuts that open in clean native App Mode.
    4. Starts Jarvis immediately and launches the app window.
#>

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

Write-Host "`n====================================================" -ForegroundColor Cyan
Write-Host "  Installing Jarvis as a Local Windows Desktop App" -ForegroundColor Cyan
Write-Host "====================================================`n" -ForegroundColor Cyan

# Step 1: Stop any running Jarvis processes so JAR/dist files are unlocked
Write-Host "[1/6] Stopping any running Jarvis services..." -ForegroundColor Yellow
& (Join-Path $root "stop-jarvis-app.ps1")
Start-Sleep -Seconds 2

# Step 2: Build React Frontend for same-origin localhost:8080 (instant speed!)
Write-Host "`n[2/6] Building React frontend bundle..." -ForegroundColor Yellow
Push-Location (Join-Path $root "jarvis-frontend")
try {
    $env:VITE_API_BASE_URL = ""
    if (-not (Test-Path "node_modules")) { npm install }
    npm run build
    if ($LASTEXITCODE -ne 0) { throw "Frontend build failed." }
} finally {
    Pop-Location
}
Write-Host "  Frontend built cleanly." -ForegroundColor Green

# Step 3: Build Playwright Worker
Write-Host "`n[3/6] Building Playwright worker..." -ForegroundColor Yellow
Push-Location (Join-Path $root "jarvis-worker")
try {
    if (-not (Test-Path "node_modules")) { npm install }
    npm run build
    if ($LASTEXITCODE -ne 0) { throw "Worker build failed." }
} finally {
    Pop-Location
}
Write-Host "  Worker built cleanly." -ForegroundColor Green

# Step 4: Package Spring Boot Backend JAR
Write-Host "`n[4/6] Packaging Spring Boot backend JAR..." -ForegroundColor Yellow
Push-Location (Join-Path $root "jarvis-backend")
try {
    mvn package -DskipTests
    if ($LASTEXITCODE -ne 0) { throw "Backend Maven package failed." }
} finally {
    Pop-Location
}
Write-Host "  Backend JAR packaged cleanly." -ForegroundColor Green

# Step 5: Create Windows Startup Auto-Run + Desktop & Start Menu App Shortcuts
Write-Host "`n[5/6] Creating Windows auto-start & Desktop/Start Menu shortcuts..." -ForegroundColor Yellow
$wsh = New-Object -ComObject WScript.Shell
$wscriptPath = Join-Path $env:WINDIR "System32\wscript.exe"

# Pick a crisp icon (Chrome/Edge/Shell icon fallback)
$iconLocation = "$env:SystemRoot\System32\SHELL32.dll,220"
foreach ($cand in @(
    "$env:ProgramFiles\Google\Chrome\Application\chrome.exe",
    "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe"
)) {
    if (Test-Path $cand) { $iconLocation = "$cand,0"; break }
}

# 5a. Windows Startup (auto-starts silently on every Windows login)
$startupDir = [Environment]::GetFolderPath("Startup")
$startupLnk = Join-Path $startupDir "Jarvis Background Service.lnk"
$scStart = $wsh.CreateShortcut($startupLnk)
$scStart.TargetPath = $wscriptPath
$scStart.Arguments = "`"$(Join-Path $root 'start-jarvis-silent.vbs')`""
$scStart.WorkingDirectory = $root
$scStart.Description = "Auto-starts Jarvis AI Job Apply Agent silently on login"
$scStart.Save()

# 5b. Desktop Shortcut ("Jarvis")
$desktopDir = [Environment]::GetFolderPath("Desktop")
$desktopLnk = Join-Path $desktopDir "Jarvis.lnk"
$scDesk = $wsh.CreateShortcut($desktopLnk)
$scDesk.TargetPath = $wscriptPath
$scDesk.Arguments = "`"$(Join-Path $root 'open-jarvis-app.vbs')`""
$scDesk.WorkingDirectory = $root
$scDesk.IconLocation = $iconLocation
$scDesk.Description = "Launch Jarvis AI Job Apply Agent"
$scDesk.Save()

# 5c. Start Menu Shortcut (so you can press Windows key -> type 'Jarvis' or pin to Taskbar!)
$programsDir = [Environment]::GetFolderPath("Programs")
$startMenuLnk = Join-Path $programsDir "Jarvis.lnk"
$scMenu = $wsh.CreateShortcut($startMenuLnk)
$scMenu.TargetPath = $wscriptPath
$scMenu.Arguments = "`"$(Join-Path $root 'open-jarvis-app.vbs')`""
$scMenu.WorkingDirectory = $root
$scMenu.IconLocation = $iconLocation
$scMenu.Description = "Launch Jarvis AI Job Apply Agent"
$scMenu.Save()

Write-Host "  Auto-start registered : $startupLnk" -ForegroundColor Green
Write-Host "  Desktop shortcut      : $desktopLnk" -ForegroundColor Green
Write-Host "  Start Menu shortcut   : $startMenuLnk" -ForegroundColor Green

# Step 6: Start silently in background & open the Jarvis App window!
Write-Host "`n[6/6] Starting Jarvis silently & launching App window..." -ForegroundColor Yellow
& (Join-Path $root "launch-jarvis-window.ps1")

Write-Host "`n====================================================" -ForegroundColor Cyan
Write-Host "  JARVIS DESKTOP APP INSTALLED & RUNNING!" -ForegroundColor Green
Write-Host "====================================================" -ForegroundColor Cyan
Write-Host "  App URL      : http://localhost:19080 (port 8080 stays 100% free!)"
Write-Host "  Worker Port  : http://localhost:19090"
Write-Host "  Desktop Icon : Double-click 'Jarvis' on your Desktop (or pin it to Taskbar)"
Write-Host "  Auto-Start   : Starts silently every time Windows boots — never restart servers again!"
Write-Host "  Logs         : $root\logs\"
Write-Host "  Stop anytime : .\stop-jarvis-app.ps1`n"
