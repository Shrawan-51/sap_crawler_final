@echo off
title SAP Database Data Viewer
echo ==================================================================
echo   SAP Database Data Viewer (PostgreSQL / H2)
echo ==================================================================
echo.

:: DB Configuration (loaded from .env if present)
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

:: Resolve Maven Command (prefer mvn.cmd on Windows)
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

call "%MVN_CMD%" compile exec:java -Dexec.mainClass="projectsap.sap.core.db.DatabaseViewer" "-Ddb.host=%DB_HOST%" "-Ddb.port=%DB_PORT%" "-Ddb.user=%DB_USER%" "-Ddb.pass=%DB_PASS%" "-Ddb.name=%DB_NAME%"

echo.
pause
