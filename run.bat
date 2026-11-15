@echo off
title SAP Subscription Billing Dashboard (PostgreSQL / Maven)
echo ===================================================
echo   SAP Subscription Billing Dashboard (Maven)
echo ===================================================
echo.

:: 1. PostgreSQL Credentials (loaded from .env if present)
if exist .env (
    for /f "usebackq tokens=1,* delims==" %%a in (".env") do (
        if "%%a"=="DB_USER" if "%DB_USER%"=="" set "DB_USER=%%b"
        if "%%a"=="DB_PASS" if "%DB_PASS%"=="" set "DB_PASS=%%b"
        if "%%a"=="DB_NAME" if "%DB_NAME%"=="" set "DB_NAME=%%b"
        if "%%a"=="DB_HOST" if "%DB_HOST%"=="" set "DB_HOST=%%b"
        if "%%a"=="DB_PORT" if "%DB_PORT%"=="" set "DB_PORT=%%b"
    )
)
if "%DB_HOST%"=="" set "DB_HOST=localhost"
if "%DB_PORT%"=="" set "DB_PORT=5432"
if "%DB_USER%"=="" set "DB_USER=postgres"
if "%DB_PASS%"=="" set "DB_PASS="
if "%DB_NAME%"=="" set "DB_NAME=sap_bills"

:: 2. Check Java
java -version >nul 2>&1
if %errorlevel% neq 0 (
    echo [ERROR] Java is not found in system PATH.
    echo Please install JDK 21+ and set JAVA_HOME.
    pause
    exit /b 1
)

:: 3. Resolve Maven Command (prefer mvn.cmd on Windows)
set "MVN_CMD=mvn.cmd"
where mvn.cmd >nul 2>&1
if %errorlevel% neq 0 (
    where mvn >nul 2>&1
    if %errorlevel% equ 0 (
        set "MVN_CMD=mvn"
    ) else (
        for /d %%I in ("C:\Program Files\JetBrains\IntelliJ IDEA*") do (
            if exist "%%I\plugins\maven\lib\maven3\bin\mvn.cmd" (
                set "MVN_CMD=%%I\plugins\maven\lib\maven3\bin\mvn.cmd"
            )
        )
    )
)

echo [1/2] Compiling Java sources with Maven...
call "%MVN_CMD%" compile
if %errorlevel% neq 0 (
    echo [ERROR] Maven compilation failed!
    pause
    exit /b 1
)

set "TARGET_PORT=8080"
netstat -ano | findstr "0.0.0.0:8080" >nul 2>&1
if %errorlevel% equ 0 set "TARGET_PORT=8085"

echo.
echo [2/2] Starting SAP Bill Dashboard Server...
echo ===================================================
echo   Connecting to PostgreSQL (db: %DB_NAME%, user: %DB_USER%)
echo   Opening browser at http://localhost:%TARGET_PORT% ...
echo   Press Ctrl+C to stop server.
echo ===================================================
echo.

:: Open browser after 3 seconds
start /b cmd /c "timeout /t 3 /nobreak >nul && start http://localhost:%TARGET_PORT%"

:: Launch Maven Server with PostgreSQL parameters
call "%MVN_CMD%" exec:java "-Ddb.host=%DB_HOST%" "-Ddb.port=%DB_PORT%" "-Ddb.user=%DB_USER%" "-Ddb.pass=%DB_PASS%" "-Ddb.name=%DB_NAME%"

pause
