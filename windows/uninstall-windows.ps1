# Run in an elevated (Administrator) PowerShell prompt
$ErrorActionPreference = "Stop"
$IsAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $IsAdmin) {
    throw "Please run uninstall-windows.ps1 as Administrator."
}

$InstallDir = Join-Path $env:ProgramFiles "Myanglish Keyboard"
$DllDst = Join-Path $InstallDir "myanglish_tsf.dll"
if (Test-Path $DllDst) {
    Start-Process -FilePath "regsvr32.exe" -ArgumentList "/u /s `"$DllDst`"" -Wait | Out-Null
    Remove-Item -Force -Recurse $InstallDir -ErrorAction SilentlyContinue
}
Write-Host "Myanglish Keyboard unregistered and removed."
