param(
    [string]$EnvFile = ".env",
    [Nullable[int]]$PortOffset = $null
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$maven = Join-Path $repoRoot "mvnw.cmd"

if (-not (Test-Path $maven)) {
    $maven = "mvn"
}

if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#")) {
            $parts = $line.Split("=", 2)
            if ($parts.Count -eq 2) {
                Set-Item -Path "Env:$($parts[0].Trim())" -Value $parts[1].Trim().Trim('"').Trim("'")
            }
        }
    }
}

if ([string]::IsNullOrWhiteSpace($env:WILDFLY_HOME)) {
    throw "Falta WILDFLY_HOME. Configuralo en .env."
}

if ($null -eq $PortOffset) {
    $parsedPortOffset = 0
    if ([int]::TryParse($env:WILDFLY_PORT_OFFSET, [ref]$parsedPortOffset)) {
        $PortOffset = $parsedPortOffset
    } else {
        $PortOffset = 0
    }
}

Write-Host "Compilando..."
& $maven clean verify

if ($LASTEXITCODE -ne 0) {
    throw "El build Maven fallo."
}

$ear = Join-Path $repoRoot "carga-ear\target\carga-ear.ear"
$deployments = Join-Path $env:WILDFLY_HOME "standalone\deployments"

if (-not (Test-Path $ear)) {
    throw "No se encontro $ear."
}

if (-not (Test-Path $deployments)) {
    throw "No se encontro la carpeta de deployments de WildFly: $deployments"
}

Copy-Item $ear (Join-Path $deployments "carga-ear.ear") -Force
Remove-Item (Join-Path $deployments "carga-ear.ear.deployed") -Force -ErrorAction SilentlyContinue
Remove-Item (Join-Path $deployments "carga-ear.ear.failed") -Force -ErrorAction SilentlyContinue
Remove-Item (Join-Path $deployments "carga-ear.ear.undeployed") -Force -ErrorAction SilentlyContinue
New-Item -ItemType File -Path (Join-Path $deployments "carga-ear.ear.dodeploy") -Force | Out-Null

Write-Host "EAR copiado a WildFly."
Write-Host "Inicia WildFly (o espera el redeploy si ya estaba iniciado) y prueba:"
$httpPort = 8080 + $PortOffset
Write-Host "http://localhost:$httpPort/carga-uy/"
Write-Host "http://localhost:$httpPort/carga-uy/api/health"
