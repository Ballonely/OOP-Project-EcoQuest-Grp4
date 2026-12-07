@echo off
setlocal
cd /d "%~dp0"

REM Runs the JUnit 5 unit tests in test\ against the game sources in src\.
REM No Maven or Gradle needed: the JUnit console launcher is downloaded once into lib\.

set "JUNIT_VERSION=1.11.4"
set "JUNIT_SHA1=44650aaff63a4dbb63cb0bf0f3725a4eb9406da1"
set "JUNIT_JAR=lib\junit-platform-console-standalone-%JUNIT_VERSION%.jar"
set "JUNIT_URL=https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/%JUNIT_VERSION%/junit-platform-console-standalone-%JUNIT_VERSION%.jar"

where java >nul 2>&1
if errorlevel 1 (
    if exist "%LOCALAPPDATA%\Programs\jdk-21\bin\java.exe" (
        set "PATH=%LOCALAPPDATA%\Programs\jdk-21\bin;%PATH%"
    ) else (
        echo Error: Java was not found in PATH or in %LOCALAPPDATA%\Programs\jdk-21\bin.
        exit /b 1
    )
)

if not exist "%JUNIT_JAR%" (
    echo Downloading JUnit console launcher %JUNIT_VERSION%...
    if not exist lib mkdir lib
    curl -sSfL -o "%JUNIT_JAR%" "%JUNIT_URL%"
    if errorlevel 1 (
        echo Could not download JUnit. Download it by hand from:
        echo   %JUNIT_URL%
        echo and save it as %JUNIT_JAR%
        if exist "%JUNIT_JAR%" del "%JUNIT_JAR%"
        exit /b 1
    )
)

REM Refuse a damaged or tampered download.
set "HASH="
for /f "delims=" %%h in ('certutil -hashfile "%JUNIT_JAR%" SHA1 ^| findstr /v ":"') do if not defined HASH set "HASH=%%h"
set "HASH=%HASH: =%"
if /i not "%HASH%"=="%JUNIT_SHA1%" (
    echo %JUNIT_JAR% has the wrong checksum. Delete it and run test.bat again.
    exit /b 1
)

echo Compiling game and tests...
if exist "build\test-classes" rmdir /s /q "build\test-classes"
mkdir "build\test-classes"
javac -encoding UTF-8 -d build\test-classes -cp "%JUNIT_JAR%;lib\jlayer-1.0.1.jar" -sourcepath "src;test" test\com\ecoquest\data\*.java test\com\ecoquest\net\*.java test\com\ecoquest\world\*.java
if errorlevel 1 (
    echo Compilation failed.
    exit /b 1
)

java -Djava.awt.headless=true -jar "%JUNIT_JAR%" execute --disable-banner --details=tree --class-path "build\test-classes;lib\jlayer-1.0.1.jar" --scan-class-path build\test-classes
exit /b %errorlevel%
