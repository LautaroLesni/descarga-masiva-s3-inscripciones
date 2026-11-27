@echo off
cd /d "%~dp0"
if not exist "target\quarkus-app\quarkus-run.jar" (
    if exist "mvnw.cmd" (
        echo Primera vez: compilando la aplicacion, puede tardar un minuto...
        call mvnw.cmd -q package -DskipTests
    ) else (
        echo Falta la aplicacion compilada ^(target\quarkus-app^) y no esta el codigo fuente para compilarla.
        pause
        exit /b 1
    )
)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Descargar Archivos.ps1"
