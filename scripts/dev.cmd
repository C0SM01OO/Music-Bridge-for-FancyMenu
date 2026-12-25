@echo off
rem Starts dev.ps1 even where Windows blocks PowerShell scripts. Applies to this call only.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0dev.ps1" %*
exit /b %ERRORLEVEL%
