@echo off
rem Chieu len PC va quay video lai (file .mp4 nam ngay trong thu muc nay)
cd /d "%~dp0"
scrcpy.exe --stay-awake --record "Mam-video-%RANDOM%.mp4"
if errorlevel 1 pause
