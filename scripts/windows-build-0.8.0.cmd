@echo off
setlocal EnableExtensions EnableDelayedExpansion

rem Silent Browser Windows release gate. Run from any cmd.exe location.
rem This script never publishes a GitHub release or deploys to a server.
set "VERSION=0.8.0"
set "ROOT=%~dp0..\.."
for %%I in ("%ROOT%") do set "ROOT=%%~fI"
set "DESKTOP=%ROOT%\desktop"
set "LOG_DIR=%ROOT%\release-logs\%VERSION%"
set "OUTPUT=%ROOT%\release\builds\%VERSION%\%RANDOM%"
set "STAGE=%ROOT%\release\Silent-Browser-%VERSION%-FirstUserPass"
if not exist "%LOG_DIR%" mkdir "%LOG_DIR%" >nul 2>&1
if not exist "%OUTPUT%" mkdir "%OUTPUT%" >nul 2>&1
if not exist "%STAGE%" mkdir "%STAGE%" >nul 2>&1
set "LOG=%LOG_DIR%\build-%RANDOM%.log"

call :main > "%LOG%" 2>&1
set "RC=%ERRORLEVEL%"
if "%RC%"=="0" (
  echo PASS - Silent Browser Windows %VERSION%
  echo Release stage: "%STAGE%"
  echo Log: "%LOG%"
) else (
  echo FAIL - Silent Browser Windows %VERSION% (exit %RC%)
  echo Read the log for the first failing check: "%LOG%"
)
exit /b %RC%

:main
echo [INFO] Silent Browser Windows release gate %VERSION%
echo [INFO] Root: %ROOT%
echo [INFO] Build output: %OUTPUT%

where node >nul 2>&1 || (echo [FAIL] node.exe is not on PATH.& exit /b 10)
where npm >nul 2>&1 || (echo [FAIL] npm.cmd is not on PATH.& exit /b 11)
where certutil >nul 2>&1 || (echo [FAIL] certutil.exe is not available.& exit /b 12)

for %%F in (package.json desktop\package.json desktop\package-lock.json desktop\electron-builder.yml desktop\src desktop\resources\icon.ico) do (
  if not exist "%ROOT%\%%F" (echo [FAIL] Missing required path: %ROOT%\%%F& exit /b 20)
)

for /f "usebackq delims=" %%V in (`node -p "require('./package.json').version"`) do set "ROOT_VERSION=%%V"
for /f "usebackq delims=" %%V in (`node -p "require('./desktop/package.json').version"`) do set "DESKTOP_VERSION=%%V"
if not "!ROOT_VERSION!"=="%VERSION%" (echo [FAIL] Root package version is !ROOT_VERSION!, expected %VERSION%.& exit /b 21)
if not "!DESKTOP_VERSION!"=="%VERSION%" (echo [FAIL] Desktop package version is !DESKTOP_VERSION!, expected %VERSION%.& exit /b 22)

echo [INFO] Installing locked desktop dependencies
call npm ci --prefix "%DESKTOP%" || (echo [FAIL] npm ci failed.& exit /b 30)
echo [INFO] TypeScript checks
call npm run typecheck --prefix "%DESKTOP%" || (echo [FAIL] TypeScript checks failed.& exit /b 31)
echo [INFO] Unit and theme-sync tests
call npm test --prefix "%DESKTOP%" || (echo [FAIL] Desktop tests failed.& exit /b 32)
echo [INFO] Production renderer and main-process build
call npm run build --prefix "%DESKTOP%" || (echo [FAIL] Desktop production build failed.& exit /b 33)

echo [INFO] Building unsigned validation installers for x64, ia32, and arm64
set "CSC_IDENTITY_AUTO_DISCOVERY=false"
pushd "%DESKTOP%"
call npx electron-builder --win nsis portable --x64 --ia32 --arm64 --publish never --config.directories.output="%OUTPUT%"
set "BUILD_RC=!ERRORLEVEL!"
popd
if not "!BUILD_RC!"=="0" (echo [FAIL] electron-builder failed with !BUILD_RC!.& exit /b 34)

set "SUMS=%STAGE%\SHA256SUMS-%VERSION%.txt"
>"%SUMS%" echo # SHA-256 checksums for Silent Browser %VERSION%
for %%A in (x64 ia32 arm64) do (
  for %%T in (Setup Portable) do (
    set "ART=%OUTPUT%\SilentBrowser-%%T-%VERSION%-%%A.exe"
    if not exist "!ART!" (echo [FAIL] Missing expected artifact: !ART!& exit /b 40)
    for %%S in ("!ART!") do if %%~zS LSS 1048576 (echo [FAIL] Artifact is unexpectedly small: !ART!& exit /b 41)
    call :write_hash "!ART!" || (echo [FAIL] Could not hash !ART!& exit /b 42)
    copy /y "!ART!" "%STAGE%\" >nul || (echo [FAIL] Could not stage !ART!& exit /b 43)
  )
)

>"%STAGE%\release-metadata.json" echo {"product":"Silent Browser","version":"%VERSION%","status":"unsigned-validation-candidate","architectures":["x64","ia32","arm64"],"website":"https://browser.silentbot.online/","signed":false,"provenanceVerified":false}
>"%STAGE%\README.txt" echo Silent Browser %VERSION% Windows validation candidate.
>>"%STAGE%\README.txt" echo These files are unsigned until the protected Windows signing workflow passes.
>>"%STAGE%\README.txt" echo x86/ia32 is a legacy architecture and does not imply Windows 7 support.
>>"%STAGE%\README.txt" echo Use the SHA256SUMS-%VERSION%.txt file to verify downloads.

echo [INFO] Runtime smoke flags were not executed because the inspected application source does not implement --version, --silent, or --query.
echo [PASS] All requested build outputs exist, are non-trivial, and have certutil SHA-256 records.
exit /b 0

:write_hash
set "HASH="
for /f "skip=1 tokens=1" %%H in ('certutil -hashfile "%~1" SHA256') do if not defined HASH set "HASH=%%H"
if not defined HASH exit /b 1
>>"%SUMS%" echo !HASH!  %~nx1
exit /b 0
