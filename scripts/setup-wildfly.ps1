param(
    [string]$EnvFile = ".env"
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$maven = Join-Path $repoRoot "mvnw.cmd"

if (-not (Test-Path $maven)) {
    $maven = "mvn"
}

function Import-DotEnv {
    param([string]$Path)

    if (-not (Test-Path $Path)) {
        throw "No se encontro $Path. Copia .env.example a .env y completa los valores."
    }

    Get-Content $Path | ForEach-Object {
        $line = $_.Trim()

        if (-not $line -or $line.StartsWith("#")) {
            return
        }

        $parts = $line.Split("=", 2)
        if ($parts.Count -ne 2) {
            return
        }

        $key = $parts[0].Trim()
        $value = $parts[1].Trim().Trim('"').Trim("'")
        Set-Item -Path "Env:$key" -Value $value
    }
}

Import-DotEnv -Path $EnvFile

$required = @(
    "WILDFLY_HOME",
    "WILDFLY_DB_HOST",
    "WILDFLY_DB_PORT",
    "WILDFLY_DB_NAME",
    "WILDFLY_DB_USER",
    "WILDFLY_DB_PASSWORD"
)

foreach ($name in $required) {
    $value = [Environment]::GetEnvironmentVariable($name)
    if ([string]::IsNullOrWhiteSpace($value) -or $value -eq "change-me") {
        throw "Falta configurar $name en $EnvFile."
    }
}

if ([string]::IsNullOrWhiteSpace($env:WILDFLY_DB_SSLMODE)) {
    $env:WILDFLY_DB_SSLMODE = "disable"
}

if ([string]::IsNullOrWhiteSpace($env:POSTGRESQL_JDBC_VERSION)) {
    $env:POSTGRESQL_JDBC_VERSION = "42.7.7"
}

$wildflyHome = $env:WILDFLY_HOME
$cli = Join-Path $wildflyHome "bin\jboss-cli.bat"

if (-not (Test-Path $cli)) {
    throw "No se encontro jboss-cli.bat en $wildflyHome. Revisa WILDFLY_HOME."
}

Write-Host "Obteniendo driver PostgreSQL $($env:POSTGRESQL_JDBC_VERSION)..."
& $maven -q dependency:get "-Dartifact=org.postgresql:postgresql:$($env:POSTGRESQL_JDBC_VERSION)"

$jdbcJar = Join-Path $HOME ".m2\repository\org\postgresql\postgresql\$($env:POSTGRESQL_JDBC_VERSION)\postgresql-$($env:POSTGRESQL_JDBC_VERSION).jar"
if (-not (Test-Path $jdbcJar)) {
    throw "No se pudo encontrar el driver JDBC descargado: $jdbcJar"
}

$moduleDir = Join-Path $wildflyHome "modules\system\layers\base\org\postgresql\main"
New-Item -ItemType Directory -Force -Path $moduleDir | Out-Null

$jarName = "postgresql-$($env:POSTGRESQL_JDBC_VERSION).jar"
Copy-Item $jdbcJar (Join-Path $moduleDir $jarName) -Force

$moduleXml = @"
<?xml version="1.0" encoding="UTF-8"?>
<module xmlns="urn:jboss:module:1.9" name="org.postgresql">
    <resources>
        <resource-root path="$jarName"/>
    </resources>
    <dependencies>
        <module name="java.se"/>
        <module name="jakarta.transaction.api"/>
    </dependencies>
</module>
"@

Set-Content -Path (Join-Path $moduleDir "module.xml") -Value $moduleXml -Encoding UTF8

$standaloneXml = Join-Path $wildflyHome "standalone\configuration\standalone.xml"
$standaloneFullXml = Join-Path $wildflyHome "standalone\configuration\standalone-full.xml"
if ((Test-Path $standaloneFullXml) -and (Test-Path $standaloneXml)) {
    if (-not (Select-String -Path $standaloneXml -Pattern "messaging-activemq" -Quiet)) {
        Write-Host "Habilitando perfil Full EE (Jakarta Messaging) en standalone.xml..."
        Copy-Item $standaloneFullXml $standaloneXml -Force
    }
}

Write-Host "Limpiando deployments locales viejos de WildFly si existen..."
& $cli --file="wildfly/repair-stale-deployments.cli"

if ($LASTEXITCODE -ne 0) {
    throw "WildFly no pudo limpiar deployments locales viejos."
}

Write-Host "Configurando CargaDS en WildFly..."
& $cli --file="wildfly/configure-datasource.cli"

if ($LASTEXITCODE -ne 0) {
    throw "WildFly no pudo configurar o probar CargaDS."
}

Write-Host ""
Write-Host "OK: java:jboss/datasources/CargaDS quedo configurado y la conexion fue probada."
