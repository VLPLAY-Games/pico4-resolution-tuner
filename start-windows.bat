@echo off
cd /d "%~dp0"
if not exist "python\python.exe" goto setup
if not exist "platform-tools\adb.exe" goto setup
goto run
:setup
echo PICO Tuner: first launch downloads portable Python and ADB from official sites.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0bootstrap-windows.ps1"
if errorlevel 1 goto failed
:run
"%~dp0python\python.exe" "%~dp0pico_tuner.py" %*
if errorlevel 1 goto failed
exit /b 0
:failed
echo Could not start PICO Tuner. See the error above and README.md.
pause
exit /b 1
