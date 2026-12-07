@echo off
setlocal
cd /d "%~dp0"

REM Check if java is in PATH or look in local JDK install
where java >nul 2>&1
if errorlevel 1 (
    if exist "%LOCALAPPDATA%\Programs\jdk-21\bin\java.exe" (
        set "PATH=%LOCALAPPDATA%\Programs\jdk-21\bin;%PATH%"
    ) else (
        echo Error: Java was not found in PATH or in %LOCALAPPDATA%\Programs\jdk-21\bin.
        echo Please ensure Java 17+ is installed.
        pause
        exit /b 1
    )
)

REM The background music is MP3 files in assets\music\; the JLayer decoder (LGPL) plays them.
REM It is downloaded once into lib\.
set "JLAYER_SHA1=2bfef7a5a4c9af2184ff74b460b6d7d24349b98a"
set "JLAYER_JAR=lib\jlayer-1.0.1.jar"
set "JLAYER_URL=https://repo1.maven.org/maven2/javazoom/jlayer/1.0.1/jlayer-1.0.1.jar"
if not exist "%JLAYER_JAR%" (
    echo Downloading the JLayer MP3 decoder...
    if not exist lib mkdir lib
    curl -sSfL -o "%JLAYER_JAR%" "%JLAYER_URL%"
    if errorlevel 1 (
        echo Could not download JLayer. Download it by hand from:
        echo   %JLAYER_URL%
        echo and save it as %JLAYER_JAR%
        if exist "%JLAYER_JAR%" del "%JLAYER_JAR%"
        pause
        exit /b 1
    )
)

REM Refuse a damaged or tampered download.
set "HASH="
for /f "delims=" %%h in ('certutil -hashfile "%JLAYER_JAR%" SHA1 ^| findstr /v ":"') do if not defined HASH set "HASH=%%h"
set "HASH=%HASH: =%"
if /i not "%HASH%"=="%JLAYER_SHA1%" (
    echo %JLAYER_JAR% has the wrong checksum. Delete it and run run.bat again.
    pause
    exit /b 1
)

REM Compile on every launch so changes to existing source files are applied
echo Compiling EcoQuest...
if not exist "bin" mkdir bin
javac -encoding UTF-8 -d bin -cp "%JLAYER_JAR%" -sourcepath src src\com\ecoquest\Main.java src\com\ecoquest\core\*.java src\com\ecoquest\data\*.java src\com\ecoquest\net\*.java src\com\ecoquest\ui\*.java src\com\ecoquest\ui\account\*.java src\com\ecoquest\util\*.java src\com\ecoquest\world\*.java src\com\ecoquest\world\props\*.java src\com\ecoquest\world\boss\*.java src\com\ecoquest\levels\tutorial\*.java src\com\ecoquest\levels\residential\*.java src\com\ecoquest\levels\park\*.java src\com\ecoquest\levels\market\*.java src\com\ecoquest\levels\beach\*.java src\com\ecoquest\levels\city\*.java
if errorlevel 1 (
    echo Compilation failed.
    pause
    exit /b 1
)

if exist "assets" (
    if not exist "bin\assets" mkdir "bin\assets"
    xcopy /y /d /q "assets\*" "bin\assets\" >nul 2>&1
)
if exist "data" (
    if not exist "bin\data" mkdir "bin\data"
    xcopy /y /d /q /s "data\*" "bin\data\" >nul 2>&1
)

echo Starting EcoQuest...
start javaw -cp "bin;%JLAYER_JAR%" com.ecoquest.Main %*
exit /b 0
