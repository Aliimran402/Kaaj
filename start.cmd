@echo off
setlocal
pushd "%~dp0" || exit /b 1

call :checkNode
if not errorlevel 1 goto launch

rem Match the Node version in the Maven web profile. Keep it local to this checkout.
set "arch=x64"
if /i "%PROCESSOR_ARCHITECTURE%"=="ARM64" set "arch=arm64"
if /i "%PROCESSOR_ARCHITEW6432%"=="ARM64" set "arch=arm64"
set "dist=node-v24.20.0-win-%arch%"
set "PATH=%CD%\target\tools\%dist%;%PATH%"
call :checkNode
if not errorlevel 1 goto launch

echo Installing Node.js 24 and npm in target\tools...
if not exist target\tools mkdir target\tools
if not exist target\tools goto failed
set "archive=target\tools\%dist%.zip"
set "checksum=6cac9ffbca8f6a47091e4b5c772e0606049c3871cb67d900c0cedde630e545ba"
if "%arch%"=="arm64" set "checksum=31c6799744de8a54601643098040c68c3697e56c94e407d61d0e5fa5f34191d7"
curl.exe -fSL --retry 2 "https://nodejs.org/dist/v24.20.0/%dist%.zip" -o "%archive%" || goto failed
powershell.exe -NoProfile -Command "if ((Get-FileHash -Algorithm SHA256 -LiteralPath $env:archive).Hash -ne $env:checksum) { throw 'Invalid Node.js checksum' }" || goto failed
"%SystemRoot%\System32\tar.exe" -xf "%archive%" -C target\tools || goto failed
del "%archive%"
call :checkNode
if errorlevel 1 goto failed

:launch
node scripts\start.mjs
set "result=%errorlevel%"
popd
exit /b %result%

:checkNode
node -e "process.exit(Number(process.versions.node.split('.')[0]) >= 24 ? 0 : 1)" >nul 2>&1
if errorlevel 1 exit /b 1
call npm.cmd ci --help >nul 2>&1
exit /b %errorlevel%

:failed
echo Cannot set up Node.js. Install Node.js 24 or newer with npm and run start.cmd again. 1>&2
popd
exit /b 1
