@echo off
setlocal enabledelayedexpansion
title RescueRoute - Tomcat Deployment Launcher
echo ===================================================
echo   RescueRoute - Building and Starting Tomcat
echo ===================================================

cd /d "%~dp0"

echo [1/3] Building WAR package...
call build.bat
if %ERRORLEVEL% NEQ 0 (
    echo [ERROR] Build failed.
    pause
    exit /b %ERRORLEVEL%
)

echo [2/3] Locating Apache Tomcat...
if "%CATALINA_HOME%"=="" (
    for /d %%T in ("C:\apache-tomcat*") do (
        if exist "%%T\bin\startup.bat" set CATALINA_HOME=%%T
    )
    for /d %%T in ("C:\Program Files\Apache Software Foundation\Tomcat*") do (
        if exist "%%T\bin\startup.bat" set CATALINA_HOME=%%T
    )
    for /d %%T in ("%USERPROFILE%\apache-tomcat*") do (
        if exist "%%T\bin\startup.bat" set CATALINA_HOME=%%T
    )
)

if "%CATALINA_HOME%"=="" (
    echo.
    echo [NOTE] CATALINA_HOME is not set and Tomcat was not auto-detected.
    echo You can run 'start-local.bat' to launch RescueRoute instantly with standalone Java!
    echo Or set CATALINA_HOME in your environment variables to your Tomcat directory.
    pause
    exit /b 1
)

if not exist "%CATALINA_HOME%\webapps" (
    echo [ERROR] Tomcat webapps directory not found at: %CATALINA_HOME%\webapps
    pause
    exit /b 1
)

echo [OK] Found Tomcat at: "%CATALINA_HOME%"
echo Copying target\rescueroute.war to Tomcat webapps...
copy /Y target\rescueroute.war "%CATALINA_HOME%\webapps\rescueroute.war"

echo [3/3] Starting Apache Tomcat Server...
if "%JAVA_HOME%"=="" (
    for /d %%D in ("C:\Program Files\Java\jdk*") do (
        if exist "%%D\bin\java.exe" set JAVA_HOME=%%D
    )
)

echo Deploying application to: http://localhost:8080/rescueroute/
call "%CATALINA_HOME%\bin\startup.bat"

echo.
echo Application deployed! Open your browser at:
echo http://localhost:8080/rescueroute/login
echo ===================================================
pause
