@echo off
setlocal EnableExtensions

set "ROOT_DIR=%~dp0.."
for %%I in ("%ROOT_DIR%") do set "ROOT_DIR=%%~fI"
where py >nul 2>nul
if not errorlevel 1 (
  py -3 "%ROOT_DIR%\scripts\package-windows-bundle.py" %*
) else (
  python "%ROOT_DIR%\scripts\package-windows-bundle.py" %*
)
exit /b %errorlevel%
