param(
    [switch]$NoBuild,
    [string]$EnvFile = ".env"
)
$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot

# 1. Verificar si Docker Desktop / daemon esta en ejecucion
$prevErrPref = $ErrorActionPreference
$ErrorActionPreference = "Continue"
try {
    $null = & docker info 2>&1
    if ($LASTEXITCODE -ne 0) {
        Write-Error "ERROR: Docker no esta en ejecucion. Por favor inicia Docker Desktop y vuelve a intentar."
        exit 1
    }
} finally {
    $ErrorActionPreference = $prevErrPref
}

# Funcion auxiliar para generar un JWT_SECRET criptograficamente seguro (48 bytes en Base64)
function New-JwtSecret {
    $bytes = New-Object byte[] 48
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return [Convert]::ToBase64String($bytes)
}

# 2. Asegurar que existe .env y que cuenta con JWT_SECRET valido (>= 32 caracteres)
$envPath = Join-Path $repoRoot $EnvFile
$envExamplePath = Join-Path $repoRoot ".env.example"
if (-not (Test-Path $envPath)) {
    if (Test-Path $envExamplePath) {
        Write-Host "Creando archivo $EnvFile a partir de .env.example..." -ForegroundColor Cyan
        Copy-Item $envExamplePath $envPath
    } else {
        Write-Warning "No se encontro $EnvFile ni .env.example."
    }
}

if (Test-Path $envPath) {
    $rawLines = [System.Collections.Generic.List[string]](Get-Content $envPath -Encoding UTF8)
    $jwtMatchIndex = -1
    $jwtValue = ""
    for ($i = 0; $i -lt $rawLines.Count; $i++) {
        if ($rawLines[$i] -match '^\s*JWT_SECRET=(.*)$') {
            $jwtMatchIndex = $i
            $jwtValue = $Matches[1].Trim().Trim('"').Trim("'")
            break
        }
    }

    if ($jwtValue.Length -lt 32) {
        $secret = New-JwtSecret
        if ($jwtMatchIndex -ge 0) {
            $rawLines[$jwtMatchIndex] = "JWT_SECRET=$secret"
        } else {
            $rawLines.Add("")
            $rawLines.Add("# Generado automaticamente por docker-start.ps1")
            $rawLines.Add("JWT_SECRET=$secret")
        }
        [IO.File]::WriteAllLines($envPath, $rawLines, (New-Object Text.UTF8Encoding $false))
        Write-Host "Se genero y configuro automaticamente JWT_SECRET en $EnvFile." -ForegroundColor Cyan
    }
}

# 3. Lanzar Docker Compose
Push-Location $repoRoot
try {
    $composeArgs = @("compose")
    if ($EnvFile -ne ".env" -and (Test-Path $envPath)) {
        $composeArgs += @("--env-file", $envPath)
    }
    $composeArgs += @("up", "-d")
    if (-not $NoBuild) {
        $composeArgs += "--build"
    }

    Write-Host "Iniciando contenedores de carga.uy (docker $($composeArgs -join ' '))..." -ForegroundColor Green
    & docker @composeArgs

    if ($LASTEXITCODE -ne 0) {
        throw "docker compose up fallo con codigo $LASTEXITCODE."
    }

    # Puertos publicados: los de .env si existen, si no los valores por defecto del compose
    $ports = @{ APP_HTTP_PORT = "8080"; APP_MGMT_PORT = "9990"; BROKER_UI_HOST_PORT = "15672"; MOCKS_HOST_PORT = "8081"; DB_HOST_PORT = "5432" }
    if (Test-Path $envPath) {
        Get-Content $envPath | ForEach-Object {
            $parts = $_.Trim().Split("=", 2)
            if ($parts.Count -eq 2 -and $ports.ContainsKey($parts[0].Trim()) -and $parts[1].Trim()) {
                $ports[$parts[0].Trim()] = $parts[1].Trim().Trim('"').Trim("'")
            }
        }
    }

    Write-Host ""
    Write-Host "============================================================" -ForegroundColor Cyan
    Write-Host "  Plataforma carga.uy iniciada con exito en Docker" -ForegroundColor Cyan
    Write-Host "============================================================" -ForegroundColor Cyan
    Write-Host "  [FRONTOFFICE WEB]" -ForegroundColor Green
    Write-Host "  * Login Frontoffice:            http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/"
    Write-Host "  * Vehiculos (RESPONSIBLE):      http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/vehiculos.html"
    Write-Host "  * Viajes (RESPONSIBLE):         http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/viajes.html"
    Write-Host "  * Nueva Guia (RESPONSIBLE):     http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/nueva-guia.html"
    Write-Host "  * Choferes (RESPONSIBLE - W11): http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/choferes.html"
    Write-Host "  * Bandeja Empresas (OFFICIAL):  http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/frontoffice/funcionarios/index.html"
    Write-Host "  * Registrar Empresa (Ciudadano):http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/frontoffice/ciudadanos/mi-empresa.html"
    Write-Host ""
    Write-Host "  [BACKOFFICE INTERNO - W12]" -ForegroundColor Green
    Write-Host "  * Login Backoffice:             http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/backoffice/"
    Write-Host "  * Usuarios y Roles (ADMIN):     http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/backoffice/administradores/index.html"
    Write-Host "  * Auditoria (ADMIN):            http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/backoffice/administradores/auditoria.html"
    Write-Host "  * Autoridades (AUTHORITY):      http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/backoffice/autoridades/index.html"
    Write-Host ""
    Write-Host "  [SERVICIOS Y INFRAESTRUCTURA]" -ForegroundColor Green
    Write-Host "  * Health Check API:             http://localhost:$($ports.APP_HTTP_PORT)/carga-uy/api/health"
    Write-Host "  * Consola WildFly:              http://127.0.0.1:$($ports.APP_MGMT_PORT)/"
    Write-Host "  * Broker RabbitMQ UI:           http://localhost:$($ports.BROKER_UI_HOST_PORT)/ (admin / admin)"
    Write-Host "  * Panel Web de Mocks:           http://localhost:$($ports.MOCKS_HOST_PORT)/ (/balanza, /tracking, /pdi)"
    Write-Host "  * Health Check Mocks:           http://localhost:$($ports.MOCKS_HOST_PORT)/health"
    Write-Host "  * PostgreSQL (carga-db):        localhost:$($ports.DB_HOST_PORT) (postgres / postgres)"
    Write-Host "============================================================" -ForegroundColor Cyan
    Write-Host "  Documentacion de endpoints y paginas: docs/ENDPOINTS.md | docs/PAGES.md" -ForegroundColor Cyan
    Write-Host "============================================================" -ForegroundColor Cyan
    Write-Host ""
    Write-Host "Para ver el estado de los contenedores:"
    Write-Host "  docker compose ps" -ForegroundColor Yellow
    Write-Host "Para ver logs en tiempo real:"
    Write-Host "  docker compose logs -f" -ForegroundColor Yellow
    Write-Host "Para detener el entorno:"
    Write-Host "  powershell -ExecutionPolicy Bypass -File scripts/docker-stop.ps1" -ForegroundColor Yellow
    Write-Host ""
} finally {
    Pop-Location
}
