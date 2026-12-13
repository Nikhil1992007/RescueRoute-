@echo off
setlocal enabledelayedexpansion
title RescueRoute Server Launcher
echo ==================================================================
echo   RescueRoute - Starting Standalone Server
echo ==================================================================

cd /d "%~dp0"

:: 1. Check if java is in PATH
set "JAVA_EXE="
set "JAVAC_EXE="

where java >nul 2>&1
if %ERRORLEVEL% EQU 0 (
    set "JAVA_EXE=java"
    where javac >nul 2>&1
    if !ERRORLEVEL! EQU 0 set "JAVAC_EXE=javac"
)

:: 2. Check JAVA_HOME if not found
if "!JAVA_EXE!"=="" (
    if defined JAVA_HOME (
        if exist "%JAVA_HOME%\bin\java.exe" (
            set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
            if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC_EXE=%JAVA_HOME%\bin\javac.exe"
        )
    )
)

:: 3. Search common JDK installation directories
if "!JAVA_EXE!"=="" (
    for /d %%D in ("C:\Program Files\Java\jdk*") do (
        if exist "%%D\bin\java.exe" (
            set "JAVA_EXE=%%D\bin\java.exe"
            if exist "%%D\bin\javac.exe" set "JAVAC_EXE=%%D\bin\javac.exe"
        )
    )
)

if "!JAVA_EXE!"=="" (
    for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk*") do (
        if exist "%%D\bin\java.exe" (
            set "JAVA_EXE=%%D\bin\java.exe"
            if exist "%%D\bin\javac.exe" set "JAVAC_EXE=%%D\bin\javac.exe"
        )
    )
)

if "!JAVA_EXE!"=="" (
    echo [ERROR] No Java runtime found on this computer.
    pause
    exit /b 1
)

echo [OK] Found Java runtime: "!JAVA_EXE!"

if not exist "target\classes" mkdir "target\classes"

:: Compile with javac if available
if not "!JAVAC_EXE!"=="" (
    echo Compiling RescueRoute source files...
    "!JAVAC_EXE!" -cp "lib\*;target\classes" -d target\classes src\main\java\*.java
    if %ERRORLEVEL% EQU 0 (
        echo Starting RescueRoute server...
        "!JAVA_EXE!" -cp "target\classes;lib\*" RescueRouteServer
        goto :END
    )
)

:: Fallback to single-file source runner (Java 11+)
echo Launching directly with Java...
"!JAVA_EXE!" src\main\java\RescueRouteServer.java

:END
pause
