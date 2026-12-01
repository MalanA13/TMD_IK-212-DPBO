@echo off
setlocal enabledelayedexpansion

echo === Eco Warrior Windows Build Script ===
set "PROJECT_DIR=%~dp0"
set "SRC_DIR=%PROJECT_DIR%src"
set "BUILD_DIR=%PROJECT_DIR%build"
set "LIB_DIR=%PROJECT_DIR%lib"

if not exist "%BUILD_DIR%" mkdir "%BUILD_DIR%"

echo Checking for SQLite JDBC driver...
set "SQLITE_JAR="
for %%f in ("%LIB_DIR%\sqlite-jdbc-*.jar") do (
    set "SQLITE_JAR=%%f"
)

if "%SQLITE_JAR%"=="" (
    echo SQLite JDBC driver not found in %LIB_DIR%.
    echo Please make sure sqlite-jdbc jar exists in lib folder.
    exit /b 1
)

echo Using SQLite JDBC: %SQLITE_JAR%
echo Compiling Java sources...

dir /s /b "%SRC_DIR%\*.java" > "%PROJECT_DIR%sources.txt"

javac -d "%BUILD_DIR%" -cp "%BUILD_DIR%;%LIB_DIR%\*" -sourcepath "%SRC_DIR%" @"%PROJECT_DIR%sources.txt"
set "COMPILE_STATUS=%ERRORLEVEL%"

del "%PROJECT_DIR%sources.txt" 2>nul

if %COMPILE_STATUS% equ 0 (
    echo.
    echo === Compilation Successful ===
    echo Classes compiled to: %BUILD_DIR%
    echo To run the game, execute: run.bat
) else (
    echo.
    echo === Compilation Failed ===
    exit /b %COMPILE_STATUS%
)
