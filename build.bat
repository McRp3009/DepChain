@echo off
setlocal enabledelayedexpansion

REM Caminhos importantes
set PROJECT_DIR=%~dp0
set TARGET_DIR=%PROJECT_DIR%target
set NODE_DIR=%PROJECT_DIR%demo_tests\node
set CLIENT_DIR=%PROJECT_DIR%demo_tests\client

REM Executar Maven clean install
echo Executando mvn clean install...
call mvn clean install
if %errorlevel% neq 0 (
    echo Erro ao executar mvn clean install!
    exit /b %errorlevel%
)
echo mvn clean install concluído com sucesso.

REM Criar diretórios de saída, se não existirem
echo Verificando diretórios de saída...
if not exist %NODE_DIR% mkdir %NODE_DIR%
if not exist %CLIENT_DIR% mkdir %CLIENT_DIR%

REM Renomear e mover node.jar
echo Verificando node-jar-with-dependencies.jar...
if exist "%TARGET_DIR%\node-jar-with-dependencies.jar" (
    echo Renomeando node-jar-with-dependencies.jar para node.jar...
    rename "%TARGET_DIR%\node-jar-with-dependencies.jar" "node.jar"
    echo Movendo node.jar para %NODE_DIR%...
    move "%TARGET_DIR%\node.jar" "%NODE_DIR%" >nul
) else (
    echo node-jar-with-dependencies.jar não encontrado!
)

REM Renomear e mover client.jar
echo Verificando client-jar-with-dependencies.jar...
if exist "%TARGET_DIR%\client-jar-with-dependencies.jar" (
    echo Renomeando client-jar-with-dependencies.jar para client.jar...
    rename "%TARGET_DIR%\client-jar-with-dependencies.jar" "client.jar"
    echo Movendo client.jar para %CLIENT_DIR%...
    move "%TARGET_DIR%\client.jar" "%CLIENT_DIR%" >nul
) else (
    echo client-jar-with-dependencies.jar não encontrado!
)

echo Concluído com sucesso!
exit /b 0