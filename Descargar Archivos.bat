@echo off
cd /d "%~dp0"
if not exist "target\quarkus-app\quarkus-run.jar" (
    echo Primera vez: compilando la aplicacion, puede tardar un minuto...
    call mvnw.cmd -q package -DskipTests
)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Descargar Archivos.ps1"
