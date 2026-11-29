@echo off
setlocal
cd /d "%~dp0"
where javac >nul 2>nul
if errorlevel 1 goto nojava
where mvn >nul 2>nul
if errorlevel 1 goto localmaven
set "MVN=mvn"
goto start
:localmaven
set "MVN=.tools\apache-maven-3.9.9\bin\mvn.cmd"
if exist "%MVN%" goto start
echo Maven not found. Downloading it once (about 9 MB)...
if not exist .tools mkdir .tools
powershell -NoProfile -Command "$ErrorActionPreference='Stop'; Invoke-WebRequest -UseBasicParsing 'https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip' -OutFile '.tools\maven.zip'; Expand-Archive -Force '.tools\maven.zip' '.tools'"
if errorlevel 1 goto nodownload
:start
echo Starting EV Connect. When you see "Started EvConnectApplication", open http://localhost:8080
call "%MVN%" spring-boot:run
pause
exit /b
:nojava
echo A JDK (version 17 or newer) is required. Install it from https://adoptium.net and run this again.
pause
exit /b 1
:nodownload
echo Could not download Maven. Install Maven, or open this folder in IntelliJ IDEA and run EvConnectApplication.
pause
exit /b 1
