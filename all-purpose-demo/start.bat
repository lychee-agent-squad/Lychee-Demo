@echo off
setlocal

if not "%~4"=="" goto usage
if "%~3"=="" goto usage

set "PLAYER_ID=%~1"
set "HOST=%~2"
set "PORT=%~3"
set "SCRIPT_DIR=%~dp0"
set "JAR_PATH=%SCRIPT_DIR%all-purpose-demo-java-client.jar"

if not exist "%JAR_PATH%" (
  echo 未找到 jar 包: "%JAR_PATH%"
  exit /b 1
)

java -jar "%JAR_PATH%" "%PLAYER_ID%" "%HOST%" "%PORT%"
exit /b %ERRORLEVEL%

:usage
echo 用法: %~nx0 ^<playerId^> ^<host^> ^<port^>
echo 示例: %~nx0 6 127.0.0.1 30000
exit /b 1
