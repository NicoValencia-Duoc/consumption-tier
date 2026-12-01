@echo off
setlocal
cd /d "%~dp0" || exit /b 1
if /i "%~1"=="debug" (
    python distribucion\empaquetar.py windows-x64 --debug
) else (
    python distribucion\empaquetar.py windows-x64
)
exit /b %errorlevel%
