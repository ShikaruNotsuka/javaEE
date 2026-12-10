param(
    [switch]$Volumes
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot

Push-Location $repoRoot
try {
    $composeArgs = @("compose", "down")
    if ($Volumes) {
        $composeArgs += "-v"
        Write-Host "Deteniendo contenedores y eliminando volumenes..." -ForegroundColor Yellow
    } else {
        Write-Host "Deteniendo contenedores de carga.uy..." -ForegroundColor Cyan
    }

    & docker @composeArgs
    Write-Host "Contenedores detenidos correctamente." -ForegroundColor Green
} finally {
    Pop-Location
}
