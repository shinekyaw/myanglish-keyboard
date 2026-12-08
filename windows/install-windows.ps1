# Run in an elevated (Administrator) PowerShell prompt
$ErrorActionPreference = "Stop"
$WinDir = Split-Path -Parent $MyInvocation.MyCommand.Path

$IsAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $IsAdmin) {
    throw "Please run install-windows.ps1 as Administrator to register the TSF COM DLL."
}

$Arch = if ($env:PROCESSOR_ARCHITECTURE -eq "ARM64") { "arm64" } else { "x64" }
$DllSrc = Join-Path $WinDir "build\$Arch\myanglish_tsf.dll"
if (-not (Test-Path $DllSrc)) {
    & (Join-Path $WinDir "build-windows.ps1")
}

$InstallDir = Join-Path $env:ProgramFiles "Myanglish Keyboard"
New-Item -ItemType Directory -Force -Path $InstallDir | Out-Null
$DllDst = Join-Path $InstallDir "myanglish_tsf.dll"
Copy-Item -Force $DllSrc $DllDst

Write-Host "==> Registering $DllDst..."
$proc = Start-Process -FilePath "regsvr32.exe" -ArgumentList "/s `"$DllDst`"" -Wait -PassThru
if ($proc.ExitCode -ne 0) {
    throw "regsvr32 failed with exit code $($proc.ExitCode)"
}

Write-Host "Myanglish Keyboard installed and registered! Press Win+Space to select Myanglish."
