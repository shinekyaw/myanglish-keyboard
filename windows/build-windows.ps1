$ErrorActionPreference = "Stop"
$WinDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Push-Location $WinDir
try {
    Write-Host "==> Building myanglish_tsf.dll (x86_64-pc-windows-msvc)..."
    cargo build --release --target x86_64-pc-windows-msvc

    $OutDir = Join-Path $WinDir "build\x64"
    New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
    Copy-Item -Force "target\x86_64-pc-windows-msvc\release\myanglish_tsf.dll" (Join-Path $OutDir "myanglish_tsf.dll")

    if ((rustup target list --installed) -contains "aarch64-pc-windows-msvc") {
        Write-Host "==> Building myanglish_tsf.dll (aarch64-pc-windows-msvc)..."
        cargo build --release --target aarch64-pc-windows-msvc
        $ArmDir = Join-Path $WinDir "build\arm64"
        New-Item -ItemType Directory -Force -Path $ArmDir | Out-Null
        Copy-Item -Force "target\aarch64-pc-windows-msvc\release\myanglish_tsf.dll" (Join-Path $ArmDir "myanglish_tsf.dll")
    }

    Write-Host "==> Windows build complete: $OutDir\myanglish_tsf.dll"
} finally {
    Pop-Location
}
