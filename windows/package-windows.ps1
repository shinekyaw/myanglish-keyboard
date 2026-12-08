$ErrorActionPreference = "Stop"
$WinDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$Version = if ($env:MYANGLISH_VERSION) { $env:MYANGLISH_VERSION } else { "1.0.0" }
$DistDir = Join-Path $WinDir "build\dist"

& (Join-Path $WinDir "build-windows.ps1")
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null

$ZipStaging = Join-Path $WinDir "build\zip-staging"
Remove-Item -Recurse -Force $ZipStaging -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $ZipStaging | Out-Null

Copy-Item -Recurse -Force (Join-Path $WinDir "build\x64") (Join-Path $ZipStaging "build\x64")
if (Test-Path (Join-Path $WinDir "build\arm64")) {
    Copy-Item -Recurse -Force (Join-Path $WinDir "build\arm64") (Join-Path $ZipStaging "build\arm64")
}
Copy-Item -Force (Join-Path $WinDir "install-windows.ps1") $ZipStaging
Copy-Item -Force (Join-Path $WinDir "uninstall-windows.ps1") $ZipStaging

$ZipPath = Join-Path $DistDir "Myanglish-Keyboard-$Version-Windows.zip"
Compress-Archive -Path "$ZipStaging\*" -DestinationPath $ZipPath -Force

if (Get-Command wix -ErrorAction SilentlyContinue) {
    Write-Host "==> Building Windows .msi via WiX..."
    $DllPath = Join-Path $WinDir "build\x64\myanglish_tsf.dll"
    $MsiPath = Join-Path $DistDir "Myanglish-Keyboard-$Version-x64.msi"
    wix build (Join-Path $WinDir "installer\Myanglish.wxs") `
        -d "ProductVersion=$Version" `
        -d "DllPath=$DllPath" `
        -arch x64 `
        -o $MsiPath
} else {
    Write-Host "WiX CLI not installed; skipping .msi (created .zip only)."
}

Get-ChildItem $DistDir
