# =====================================================================
# Lanzador de "Descarga de archivos de inscripcion".
# La primera vez pide los datos de conexion a Oracle y a S3 y los
# guarda en "conexion.json" (al lado de este script) para no volver
# a pedirlos. Despues arranca la aplicacion ya compilada.
# =====================================================================

$ErrorActionPreference = 'Stop'
$carpetaScript = $PSScriptRoot
$archivoConfig = Join-Path $carpetaScript "conexion.json"
$jar = Join-Path $carpetaScript "target\quarkus-app\quarkus-run.jar"
$javaPropio = Join-Path $carpetaScript "runtime\bin\java.exe"
$javaExe = if (Test-Path $javaPropio) { $javaPropio } else { "java" }

function Pausar-Salir {
    Write-Host ""
    Read-Host "Presione ENTER para cerrar esta ventana"
    exit
}

Clear-Host
Write-Host "==================================================================="
Write-Host " Descarga de archivos de inscripcion"
Write-Host "==================================================================="

if (-not (Test-Path $jar)) {
    Write-Host ""
    Write-Host "No encuentro la aplicacion compilada." -ForegroundColor Red
    Write-Host "Falta: $jar" -ForegroundColor Red
    Write-Host "Pida que le compilen el proyecto (mvnw package) y vuelva a intentar."
    Pausar-Salir
}

$config = $null
if (Test-Path $archivoConfig) {
    try {
        $config = Get-Content $archivoConfig -Raw | ConvertFrom-Json
    } catch {
        $config = $null
    }
}

$usarGuardada = $false
if ($config) {
    Write-Host ""
    Write-Host "Ya hay datos de conexion guardados (host: $($config.dbHost))."
    $resp = Read-Host "Usar esos datos? (s/n)"
    if ($resp -eq 's') { $usarGuardada = $true }
}

if (-not $usarGuardada) {
    Write-Host ""
    Write-Host "-------------------------------------------------------------------"
    Write-Host "Configuracion inicial - datos de conexion"
    Write-Host "-------------------------------------------------------------------"
    Write-Host ""
    Write-Host "Base de datos (Oracle):"
    $dbHost  = Read-Host "  Host / IP"
    $dbPort  = Read-Host "  Puerto (ENTER = 1521)"
    if ([string]::IsNullOrWhiteSpace($dbPort)) { $dbPort = "1521" }
    $dbSid   = Read-Host "  SID o nombre de servicio"
    $tipoId  = Read-Host "  Lo anterior es un 'Service Name' (no un SID)? (s/n, ENTER = s)"
    $dbEsServiceName = -not ($tipoId -eq 'n')
    $dbUser  = Read-Host "  Usuario"
    $dbPass  = Read-Host "  Password"
    $dbSchema = Read-Host "  Esquema de las tablas (ENTER = mismo que el usuario)"

    Write-Host ""
    Write-Host "Almacenamiento de archivos (S3):"
    $s3Endpoint  = Read-Host "  Endpoint (ej: https://dev.hcpi.gcba.gob.ar)"
    $s3Port      = Read-Host "  Puerto (ENTER = 443)"
    if ([string]::IsNullOrWhiteSpace($s3Port)) { $s3Port = "443" }
    $s3AccessKey = Read-Host "  Access key"
    $s3SecretKey = Read-Host "  Secret key"
    $s3Bucket    = Read-Host "  Nombre del bucket"

    $config = [PSCustomObject]@{
        dbHost           = $dbHost
        dbPort           = $dbPort
        dbSid            = $dbSid
        dbEsServiceName  = $dbEsServiceName
        dbUser           = $dbUser
        dbPass           = $dbPass
        dbSchema         = $dbSchema
        s3Endpoint  = $s3Endpoint
        s3Port      = $s3Port
        s3AccessKey = $s3AccessKey
        s3SecretKey = $s3SecretKey
        s3Bucket    = $s3Bucket
    }

    $config | ConvertTo-Json | Set-Content -Path $archivoConfig -Encoding utf8
    Write-Host ""
    Write-Host "Datos guardados en: $archivoConfig" -ForegroundColor Green
    Write-Host "(la proxima vez no se van a volver a pedir)"
}

if ($config.dbEsServiceName) {
    $env:QUARKUS_DATASOURCE_JDBC_URL = "jdbc:oracle:thin:@//$($config.dbHost):$($config.dbPort)/$($config.dbSid)"
} else {
    $env:QUARKUS_DATASOURCE_JDBC_URL = "jdbc:oracle:thin:@$($config.dbHost):$($config.dbPort):$($config.dbSid)"
}
$env:QUARKUS_DATASOURCE_USERNAME = $config.dbUser
$env:QUARKUS_DATASOURCE_PASSWORD = $config.dbPass
if (-not [string]::IsNullOrWhiteSpace($config.dbSchema)) {
    $env:QUARKUS_HIBERNATE_ORM_DATABASE_DEFAULT_SCHEMA = $config.dbSchema
}
$env:APP_S3_ENDPOINT    = $config.s3Endpoint
$env:APP_S3_PORT        = $config.s3Port
$env:APP_S3_ACCESSKEY   = $config.s3AccessKey
$env:APP_S3_SECRETKEY   = $config.s3SecretKey
$env:APP_S3_BUCKETNAME  = $config.s3Bucket

Write-Host ""
Write-Host "Iniciando..."
Write-Host ""

& $javaExe -jar $jar

Pausar-Salir
