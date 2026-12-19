@echo off
rem Chieu dien thoai len PC qua cap USB
cd /d "%~dp0"
scrcpy.exe --stay-awake --window-title "Mam - dien thoai"
if errorlevel 1 pause
