@echo off
setlocal
pushd "%~dp0" || exit /b 1
chcp 65001 >nul
where java.exe >nul 2>nul
if errorlevel 1 (
    echo Java 21 is required. Install a 64-bit JDK 21 and add it to PATH.
    pause
    popd
    exit /b 1
)
if not exist "service-mailer.jar" (
    echo Extract the full ZIP before starting the application.
    pause
    popd
    exit /b 1
)
java.exe -jar "service-mailer.jar" --gui
set "mailer_exit=%errorlevel%"
if not "%mailer_exit%"=="0" pause
popd
exit /b %mailer_exit%
