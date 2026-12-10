#Requires -Version 5.1
<#
.SYNOPSIS
    Ensures Jarvis background services are up on port 19080 and opens Jarvis in a clean native-style App window.
#>

$ErrorActionPreference = "SilentlyContinue"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$appUrl = "http://localhost:19080"

function Test-BackendUp {
    try {
        $resp = Invoke-WebRequest -Uri "$appUrl/actuator/health" -UseBasicParsing -TimeoutSec 2
        return ($resp.StatusCode -eq 200)
    } catch {
        return $false
    }
}

# Start silently in background if not already running
if (-not (Test-BackendUp)) {
    & (Join-Path $root "start-jarvis-background.ps1")
    for ($i = 0; $i -lt 45; $i++) {
        Start-Sleep -Seconds 1
        if (Test-BackendUp) { break }
    }
}

# Launch in clean standalone App Mode (Chrome or Edge — zero URL bar/tab clutter, feels like a desktop app)
$browserCandidates = @(
    "$env:ProgramFiles\Google\Chrome\Application\chrome.exe",
    "${env:ProgramFiles(x86)}\Google\Chrome\Application\chrome.exe",
    "$env:LOCALAPPDATA\Google\Chrome\Application\chrome.exe",
    "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe",
    "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe"
)

$browser = $browserCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if ($browser) {
    Start-Process -FilePath $browser -ArgumentList "--app=$appUrl", "--new-window"
} else {
    Start-Process $appUrl
}
