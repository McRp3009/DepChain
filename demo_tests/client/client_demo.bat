@echo off
setlocal enabledelayedexpansion

:: Check if the configuration file and port arguments are provided
if "%1"=="" (
    echo Usage: %0 config-file port name behavior
    exit /b 1
)
if "%2"=="" (
    echo Usage: %0 config-file port name behavior
    exit /b 1
)
if "%3"=="" (
    echo Usage: %0 config-file port name behavior
    exit /b 1
)

if "%4"=="" (
    echo Usage: %0 config-file port name behavior
    exit /b 1
)

:: Set the paths
set JAR_NAME_CLIENT=client.jar
set CONFIG_FILE=%1
set PORT=%2
set NAME=%3
set BEHAVIOR=%4

:: Run the client instance
start "Client Instance" java -jar %JAR_NAME_CLIENT% %CONFIG_FILE% %PORT% %NAME% %BEHAVIOR%

endlocal