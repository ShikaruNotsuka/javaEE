<#
.SYNOPSIS
  Aplica las migraciones de supabase/migrations, en orden, a una base PostgreSQL (por ejemplo, la de Antel).

.DESCRIPTION
  - Usa psql desde la imagen postgres:16-alpine: no hace falta instalar PostgreSQL, solo Docker.
  - Lleva la cuenta de lo aplicado en la tabla schema_migrations: se puede correr varias veces
    y solo aplica las migraciones nuevas.
  - Cada migración corre en una transacción y con ON_ERROR_STOP: si falla, no queda a medias,
    no se registra como aplicada y el script se detiene.
  - La contraseña se pide por teclado, o se toma de la variable de entorno PGPASSWORD.
    Nunca va en la línea de comandos.

.EXAMPLE
  # Base de Antel (pide la contraseña)
  powershell -ExecutionPolicy Bypass -File scripts/migrate-db.ps1 -DbHost <host> -DbName <base> -DbUser <usuario>

.EXAMPLE
  # Ver qué se aplicaría, sin aplicar nada
  powershell -ExecutionPolicy Bypass -File scripts/migrate-db.ps1 -DbHost <host> -DbName <base> -DbUser <usuario> -DryRun
#>
param(
    [Parameter(Mandatory = $true)] [string]$DbHost,
    [int]$DbPort = 5432,
    [Parameter(Mandatory = $true)] [string]$DbName,
    [Parameter(Mandatory = $true)] [string]$DbUser,
    [ValidateSet("disable", "require", "verify-full")] [string]$SslMode = "require",
    [switch]$DryRun,
    [switch]$Baseline,
    [string]$PsqlImage = "postgres:16-alpine"
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$migrationsDir = Join-Path $repoRoot "supabase\migrations"

# Datos de conexión: psql los lee de estas variables (docker run -e NOMBRE las copia sin escribir el valor)
$env:PGHOST = $DbHost
$env:PGPORT = "$DbPort"
$env:PGDATABASE = $DbName
$env:PGUSER = $DbUser
$env:PGSSLMODE = $SslMode

$askedPassword = $false
if ([string]::IsNullOrEmpty($env:PGPASSWORD)) {
    $secure = Read-Host "Contraseña de $DbUser en $DbHost/$DbName" -AsSecureString
    $env:PGPASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
        [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
    $askedPassword = $true
}

function Invoke-Psql {
    param([string[]]$PsqlArgs)
    & docker run --rm -i `
        -e PGHOST -e PGPORT -e PGDATABASE -e PGUSER -e PGPASSWORD -e PGSSLMODE `
        -v "${migrationsDir}:/migrations:ro" `
        $PsqlImage psql -X -q -v ON_ERROR_STOP=1 @PsqlArgs
    if ($LASTEXITCODE -ne 0) {
        throw "psql terminó con error (código $LASTEXITCODE)."
    }
}

function Get-PsqlLines {
    param([string]$Sql)
    return @(Invoke-Psql @("-t", "-A", "-c", $Sql) | Where-Object { $_ -and $_.Trim() })
}

try {
    # 1. Conexión
    $version = Get-PsqlLines "select version();"
    Write-Host "Conectado a $DbHost/$DbName como $DbUser" -ForegroundColor Green
    Write-Host "  $($version[0])" -ForegroundColor DarkGray

    # 2. Qué está aplicado
    $hasTable = (Get-PsqlLines "select to_regclass('public.schema_migrations') is not null;")[0] -eq "t"
    if (-not $hasTable -and -not $DryRun) {
        Invoke-Psql @("-c", @"
create table if not exists schema_migrations (
  filename varchar(255) primary key,
  applied_at timestamptz not null default now()
);
"@)
        $hasTable = $true
    }
    $applied = @()
    if ($hasTable) {
        $applied = Get-PsqlLines "select filename from schema_migrations order by filename;"
    }

    # 3. Qué falta, en orden
    $files = Get-ChildItem $migrationsDir -Filter *.sql | Sort-Object Name
    $pending = @($files | Where-Object { $applied -notcontains $_.Name })

    Write-Host ""
    Write-Host "Migraciones: $($files.Count) en el repo, $($applied.Count) aplicadas, $($pending.Count) pendientes"
    foreach ($f in $files) {
        $mark = if ($applied -contains $f.Name) { "[aplicada]" } else { "[pendiente]" }
        Write-Host "  $mark $($f.Name)"
    }

    if ($pending.Count -eq 0) {
        Write-Host ""
        Write-Host "No hay nada para aplicar." -ForegroundColor Green
        return
    }
    if ($DryRun) {
        Write-Host ""
        Write-Host "DryRun: no se aplicó nada." -ForegroundColor Yellow
        return
    }

    # 4. Aplicar (o solo registrar, con -Baseline)
    foreach ($f in $pending) {
        $record = "insert into schema_migrations (filename) values ('$($f.Name)');"
        if ($Baseline) {
            Invoke-Psql @("-c", $record)
            Write-Host "  registrada sin correr: $($f.Name)" -ForegroundColor Yellow
        } else {
            Write-Host "  aplicando $($f.Name)..."
            # La migración y su registro van en la MISMA transacción: o quedan las dos cosas o ninguna
            Invoke-Psql @("--single-transaction", "-f", "/migrations/$($f.Name)", "-c", $record)
            Write-Host "  OK $($f.Name)" -ForegroundColor Green
        }
    }

    Write-Host ""
    Write-Host "Listo: $($pending.Count) migración(es) procesada(s)." -ForegroundColor Green
}
finally {
    if ($askedPassword) {
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    }
}