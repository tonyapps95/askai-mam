@echo off
chcp 65001 >nul
cd /d "%~dp0"
:loop
python -m orb_bot run
echo Bot dung lai, khoi dong lai sau 30 giay...
timeout /t 30 >nul
goto loop
