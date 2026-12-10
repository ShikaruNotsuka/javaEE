param(
    [string]$EnvFile = ".env",
    [Nullable[int]]$PortOffset = $null
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$envPath = Join-Path $repoRoot $EnvFile

if (-not (Test-Path $envPath)) {
    throw "No se encontro $envPath. Copia .env.example a .env y completa los valores."
}

Get-Content $envPath | ForEach-Object {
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

if ([string]::IsNullOrWhiteSpace($env:WILDFLY_HOME)) {
    throw "Falta WILDFLY_HOME en $envPath."
}

if ($null -eq $PortOffset) {
    $parsedPortOffset = 0
    if ([int]::TryParse($env:WILDFLY_PORT_OFFSET, [ref]$parsedPortOffset)) {
        $PortOffset = $parsedPortOffset
    } else {
        $PortOffset = 0
    }
}

$standalone = Join-Path $env:WILDFLY_HOME "bin\standalone.bat"
if (-not (Test-Path $standalone)) {
    throw "No se encontro standalone.bat en $env:WILDFLY_HOME. Revisa WILDFLY_HOME."
}

$httpPort = 8080 + $PortOffset
Write-Host "Iniciando WildFly en http://localhost:$httpPort ..."
& $standalone "-Djboss.socket.binding.port-offset=$PortOffset"
