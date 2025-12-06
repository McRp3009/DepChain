@echo off
setlocal enabledelayedexpansion

:: Check if the configuration file argument is provided
if "%1"=="" (
    echo Usage: %0 config-file
    exit /b 1
)

:: Set the paths
set JAR_NAME_NODE=node.jar
set CONFIG_FILE=%1

:: Run 4 instances of NodeDemo with different node IDs
for /L %%i in (0,1,3) do (
    start "NodeDemo Instance %%i" java -jar %JAR_NAME_NODE% %CONFIG_FILE% %%i
    timeout /t 1 /nobreak > nul
)

endlocal