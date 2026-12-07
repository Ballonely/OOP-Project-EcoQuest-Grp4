@echo off
setlocal
cd /d "%~dp0"

REM Runs the EcoQuest online server on this PC, for testing before (or instead of) Render.
REM Needs DATABASE_URL, e.g.:
REM   set DATABASE_URL=postgres://postgres:secret@localhost:5432/ecoquest
REM   server.bat
REM Then, in another window:  set ECOQUEST_SERVER=http://localhost:8080  and  run.bat
REM (see docs\DEPLOY.md). The PostgreSQL JDBC driver is downloaded once into lib\.

if "%DATABASE_URL%"=="" (
    echo Set DATABASE_URL to your PostgreSQL connection string first. See docs\DEPLOY.md.
    exit /b 1
)

where java >nul 2>&1
if errorlevel 1 (
    if exist "%LOCALAPPDATA%\Programs\jdk-21\bin\java.exe" (
        set "PATH=%LOCALAPPDATA%\Programs\jdk-21\bin;%PATH%"
    ) else (
        echo Error: Java was not found in PATH or in %LOCALAPPDATA%\Programs\jdk-21\bin.
        exit /b 1
    )
)

set "PGJDBC_SHA1=b914f940d45e3a661e9faab38b0091f432b65c27"
set "PGJDBC_JAR=lib\postgresql-42.7.15.jar"
set "PGJDBC_URL=https://repo1.maven.org/maven2/org/postgresql/postgresql/42.7.15/postgresql-42.7.15.jar"
if not exist "%PGJDBC_JAR%" (
    echo Downloading the PostgreSQL JDBC driver...
    if not exist lib mkdir lib
    curl -sSfL -o "%PGJDBC_JAR%" "%PGJDBC_URL%"
    if errorlevel 1 (
        echo Could not download the driver. Download it by hand from:
        echo   %PGJDBC_URL%
        echo and save it as %PGJDBC_JAR%
        if exist "%PGJDBC_JAR%" del "%PGJDBC_JAR%"
        exit /b 1
    )
)

REM Refuse a damaged or tampered download.
set "HASH="
for /f "delims=" %%h in ('certutil -hashfile "%PGJDBC_JAR%" SHA1 ^| findstr /v ":"') do if not defined HASH set "HASH=%%h"
set "HASH=%HASH: =%"
if /i not "%HASH%"=="%PGJDBC_SHA1%" (
    echo %PGJDBC_JAR% has the wrong checksum. Delete it and run server.bat again.
    exit /b 1
)

echo Compiling the EcoQuest server...
if exist "build\server-classes" rmdir /s /q "build\server-classes"
mkdir "build\server-classes"
javac -encoding UTF-8 -d build\server-classes -cp "%PGJDBC_JAR%" -sourcepath "server\src;src" server\src\com\ecoquest\server\EcoQuestServer.java
if errorlevel 1 (
    echo Compilation failed.
    exit /b 1
)

java -cp "build\server-classes;%PGJDBC_JAR%" com.ecoquest.server.EcoQuestServer
exit /b %errorlevel%
