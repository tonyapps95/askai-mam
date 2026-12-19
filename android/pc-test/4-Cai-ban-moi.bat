@echo off
chcp 65001 >nul
cd /d "%~dp0"
rem Tim file AskAI-Mam*.apk moi nhat trong thu muc Downloads
set "APK="
for /f "delims=" %%F in ('dir /b /o-d "%USERPROFILE%\Downloads\AskAI-Mam*.apk" 2^>nul') do if not defined APK set "APK=%USERPROFILE%\Downloads\%%F"
if not defined APK (
  echo Khong thay file AskAI-Mam*.apk trong Downloads.
  echo Hay tai APK moi tu Claude ve thu muc Downloads roi chay lai.
  pause & exit /b 1
)
echo Dang cai: %APK%
adb.exe install -r "%APK%"
if errorlevel 1 (
  echo.
  echo Cai loi. Kiem tra: dien thoai da cam cap / bat Go loi USB chua?
  pause & exit /b 1
)
adb.exe shell monkey -p com.askai.mam -c android.intent.category.LAUNCHER 1 >nul 2>&1
echo Xong! Mam da duoc cap nhat va mo len.
timeout /t 3 >nul
