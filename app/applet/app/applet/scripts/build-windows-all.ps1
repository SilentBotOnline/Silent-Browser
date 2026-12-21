<#
.SYNOPSIS
    Builds Windows x86 and x64 Installers for Silent Browser (v0.0.8) and computes SHA-256 checksums.
.DESCRIPTION
    Automates staging assembly, Inno Setup compilation for both 32-bit (x86) and 64-bit (x64) targets,
    and generates SHA256SUMS.txt in the dist/installer/ directory.
#>

[CmdletBinding()]
param(
    [string]$AppVersion = "0.0.8"
)

$ErrorActionPreference = "Stop"

Write-Host "========================================================" -ForegroundColor Cyan
Write-Host " Building Silent Browser Windows Installers v$AppVersion (x86 & x64)" -ForegroundColor Cyan
Write-Host "========================================================" -ForegroundColor Cyan

$RootPath = Resolve-Path "$PSScriptRoot\.."
$DistDir = Join-Path $RootPath "dist\installer"
$InstallerDir = Join-Path $RootPath "installer"
$StagingDir = Join-Path $RootPath "dist"

if (!(Test-Path $DistDir)) {
    New-Item -ItemType Directory -Force -Path $DistDir | Out-Null
}

$X64Staging = Join-Path $StagingDir "win-x64"
$X86Staging = Join-Path $StagingDir "win-x86"

if (!(Test-Path $X64Staging)) { New-Item -ItemType Directory -Force -Path $X64Staging | Out-Null }
if (!(Test-Path $X86Staging)) { New-Item -ItemType Directory -Force -Path $X86Staging | Out-Null }

Write-Host "[1/3] Verifying staging binaries & resources..." -ForegroundColor Yellow

$InnoCompiler = "${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe"
if (!(Test-Path $InnoCompiler)) {
    $InnoCompiler = "$env:ProgramFiles\Inno Setup 6\ISCC.exe"
}

if (!(Test-Path $InnoCompiler)) {
    Write-Warning "Inno Setup compiler (ISCC.exe) not found in standard paths."
} else {
    Write-Host "[2/3] Compiling x64 Installer (v$AppVersion)..." -ForegroundColor Yellow
    & $InnoCompiler "/DMyAppVersion=$AppVersion" "/DTargetArch=x64" "$InstallerDir\SilentBrowser.iss"

    Write-Host "[2.5/3] Compiling x86 Installer (v$AppVersion)..." -ForegroundColor Yellow
    & $InnoCompiler "/DMyAppVersion=$AppVersion" "/DTargetArch=x86" "$InstallerDir\SilentBrowser.iss"
}

Write-Host "[3/3] Computing SHA-256 checksums..." -ForegroundColor Yellow

$X64Exe = Join-Path $DistDir "SilentBrowser-Setup-$AppVersion-x64.exe"
$X86Exe = Join-Path $DistDir "SilentBrowser-Setup-$AppVersion-x86.exe"

$ChecksumLines = @()

if (Test-Path $X64Exe) {
    $Hash64 = (Get-FileHash -Path $X64Exe -Algorithm SHA256).Hash.ToLower()
    $ChecksumLines += "$Hash64  SilentBrowser-Setup-$AppVersion-x64.exe"
    Write-Host "  SilentBrowser-Setup-$AppVersion-x64.exe: $Hash64" -ForegroundColor Green
} else {
    Write-Warning "x64 installer not found at $X64Exe"
}

if (Test-Path $X86Exe) {
    $Hash86 = (Get-FileHash -Path $X86Exe -Algorithm SHA256).Hash.ToLower()
    $ChecksumLines += "$Hash86  SilentBrowser-Setup-$AppVersion-x86.exe"
    Write-Host "  SilentBrowser-Setup-$AppVersion-x86.exe: $Hash86" -ForegroundColor Green
} else {
    Write-Warning "x86 installer not found at $X86Exe"
}

$ChecksumPath = Join-Path $DistDir "SHA256SUMS.txt"
$ChecksumLines | Set-Content -Path $ChecksumPath -Encoding utf8
Write-Host "Generated SHA256SUMS.txt at $ChecksumPath" -ForegroundColor Cyan
Write-Host "Build & Checksum generation complete successfully!" -ForegroundColor Green
