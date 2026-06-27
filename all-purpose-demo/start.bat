@echo off
setlocal

rem 策略档位配置：把下面默认值改成 winrate 或 l0/l1/l2/l3/l4/l5/l6，即可让同一个全能型 demo 切换风格。
rem 最终强档也是配置组合；可按需设置 strength 或外部 config，环境变量优先于这里的默认值。
set "DEFAULT_ALL_PURPOSE_PROFILE=winrate"
set "DEFAULT_ALL_PURPOSE_STRENGTH="
set "DEFAULT_ALL_PURPOSE_CONFIG="
if "%ALL_PURPOSE_PROFILE%"=="" set "ALL_PURPOSE_PROFILE=%DEFAULT_ALL_PURPOSE_PROFILE%"
if "%ALL_PURPOSE_STRENGTH%"=="" set "ALL_PURPOSE_STRENGTH=%DEFAULT_ALL_PURPOSE_STRENGTH%"
if "%ALL_PURPOSE_CONFIG%"=="" set "ALL_PURPOSE_CONFIG=%DEFAULT_ALL_PURPOSE_CONFIG%"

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
echo 策略档位: 修改脚本顶部 DEFAULT_ALL_PURPOSE_PROFILE，或运行前设置 ALL_PURPOSE_PROFILE 环境变量
exit /b 1
