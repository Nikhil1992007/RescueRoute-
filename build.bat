@echo off
setlocal enabledelayedexpansion
title RescueRoute - Build Script
echo ==================================================================
echo   RescueRoute - Building Application and Packaging WAR
echo ==================================================================

cd /d "%~dp0"

set "JAVA_EXE="
set "JAVAC_EXE="
set "JAR_EXE="

where javac >nul 2>&1
if %ERRORLEVEL% EQU 0 (
    set "JAVAC_EXE=javac"
    set "JAVA_EXE=java"
)

for /d %%D in ("C:\Program Files\Java\jdk*") do (
    if exist "%%D\bin\javac.exe" set "JAVAC_EXE=%%D\bin\javac.exe"
    if exist "%%D\bin\java.exe" set "JAVA_EXE=%%D\bin\java.exe"
    if exist "%%D\bin\jar.exe" set "JAR_EXE=%%D\bin\jar.exe"
)

if "!JAVAC_EXE!"=="" (
    if defined JAVA_HOME (
        if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC_EXE=%JAVA_HOME%\bin\javac.exe"
        if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
        if exist "%JAVA_HOME%\bin\jar.exe" set "JAR_EXE=%JAVA_HOME%\bin\jar.exe"
    )
)

if "!JAVAC_EXE!"=="" (
    echo [ERROR] Java Development Kit compiler javac was not found.
    exit /b 1
)

echo [OK] Using compiler: "!JAVAC_EXE!"
if not "!JAR_EXE!"=="" echo [OK] Using archiver: "!JAR_EXE!"

if not exist "target\classes" mkdir "target\classes"
if not exist "target\rescueroute\WEB-INF\classes" mkdir "target\rescueroute\WEB-INF\classes"
if not exist "target\rescueroute\WEB-INF\lib" mkdir "target\rescueroute\WEB-INF\lib"

echo [1/3] Compiling Java classes...
"!JAVAC_EXE!" -cp "lib\*" -d target\classes src\main\java\*.java
if %ERRORLEVEL% NEQ 0 (
    echo [ERROR] Compilation failed.
    exit /b %ERRORLEVEL%
)
echo [OK] Compilation successful!

echo [2/3] Assembling WAR layout...
copy /Y src\main\webapp\index.jsp target\rescueroute\ >nul
copy /Y src\main\webapp\login.jsp target\rescueroute\ >nul
copy /Y src\main\webapp\WEB-INF\web.xml target\rescueroute\WEB-INF\ >nul
copy /Y lib\*.jar target\rescueroute\WEB-INF\lib\ >nul
copy /Y target\classes\*.class target\rescueroute\WEB-INF\classes\ >nul
if exist "src\main\resources\db.properties" copy /Y src\main\resources\db.properties target\classes\ >nul
if exist "src\main\resources\db.properties" copy /Y src\main\resources\db.properties target\rescueroute\WEB-INF\classes\ >nul

echo [3/3] Packaging target\rescueroute.war...
if not "!JAR_EXE!"=="" (
    "!JAR_EXE!" -cvf target\rescueroute.war -C target\rescueroute . >nul
    echo [SUCCESS] target\rescueroute.war created successfully!
) else (
    echo [INFO] jar tool not found; assembled WAR folder ready at target\rescueroute
)

echo.
echo ==================================================================
echo   Build Complete!
echo   - To run standalone: run 'start-local.bat'
echo   - To run on Tomcat: deploy 'target\rescueroute.war' or run 'run-tomcat.bat'
echo ==================================================================
