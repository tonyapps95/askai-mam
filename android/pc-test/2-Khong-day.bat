@echo off
rem Lan dau: cam cap USB, chay file nay, roi rut cap ra. Lan sau chi can chay file nay.
cd /d "%~dp0"
scrcpy.exe --tcpip --stay-awake --window-title "Mam - dien thoai (khong day)"
if errorlevel 1 pause
