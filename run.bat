@echo off
setlocal

set "PROJECT_DIR=%~dp0"
set "BUILD_DIR=%PROJECT_DIR%build"
set "LIB_DIR=%PROJECT_DIR%lib"

echo === Eco Warrior: Aksi Aspirasi Konoha ===

if not exist "%BUILD_DIR%" (
    echo Build directory not found. Compiling first...
    call "%PROJECT_DIR%compile.bat"
)

set "CLASSPATH=%BUILD_DIR%;%LIB_DIR%\*"

java -cp "%CLASSPATH%" ^
    -Djava.awt.headless=false ^
    -Dsun.java2d.opengl=false ^
    -Dsun.java2d.noddraw=true ^
    -Dsun.java2d.uiScale.enabled=false ^
    -Xmx512m ^
    -Xms256m ^
    com.ecowarrior.Main

exit /b %ERRORLEVEL%
