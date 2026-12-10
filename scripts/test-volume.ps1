param(
    [ValidateRange(1024, 65535)][int]$Port = 18480,
    [string]$Levels = '1,4,10',
    [string]$IngestRates = '25,50,100,200,400',
    [string]$AppMemory = '',
    [string]$DbMemory = '',
    [string]$OutDir = '',
    [string]$RunnerArgs = '',
    [switch]$SkipBuild,
    [switch]$KeepRunning
)
# Prueba de volumen (tests/volume). Levanta un entorno descartable con su propio proyecto de
# compose (contenedores, red y volumen propios; no toca el stack de desarrollo), hace crecer la
# base por niveles y mide tiempos, throughput, estabilidad y escalabilidad.
#
# IDE y OSRM apuntan a una dirección local cerrada: la prueba nunca llama a las APIs públicas.
# -AppMemory / -DbMemory (por ejemplo 2g) limitan la memoria para parecerse a los nodos de Antel.
# -RunnerArgs pasa opciones al runner, por ejemplo '--read-rate 10 --step-seconds 30'.
# Requiere Docker y Python 3.9+.

$ErrorActionPreference = 'Stop'
$taskRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$taskProject = 'carga-volume-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$taskDirectory = Join-Path $taskRoot "target/$taskProject"
$null = New-Item -ItemType Directory -Path $taskDirectory -Force
$taskCompose = Join-Path $taskDirectory 'compose.yml'
$taskMigrations = (Join-Path $taskRoot 'supabase/migrations').Replace('\', '/')
$taskJwt = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
if (-not $OutDir) { $OutDir = Join-Path $taskDirectory 'resultados' }
$taskSucceeded = $false

$appLimit = if ($AppMemory) { "    mem_limit: $AppMemory" } else { '' }
$dbLimit = if ($DbMemory) { "    mem_limit: $DbMemory" } else { '' }

@"
services:
  db:
    image: postgres:16-alpine
    # 64 MB (el valor por defecto de Docker) no alcanza para VACUUM en paralelo con millones de filas
    shm_size: 1g
$dbLimit
    environment:
      POSTGRES_DB: carga_volume
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: volume_test_only
    volumes:
      - dbdata:/var/lib/postgresql/data
      - type: bind
        source: "$taskMigrations"
        target: /docker-entrypoint-initdb.d
        read_only: true
    healthcheck:
      test: [CMD-SHELL, 'pg_isready -U postgres -d carga_volume']
      interval: 2s
      timeout: 3s
      retries: 60
  app:
    image: carga-volume-test:local
$appLimit
    environment:
      DB_HOST: db
      DB_PORT: '5432'
      DB_NAME: carga_volume
      DB_USER: postgres
      DB_PASSWORD: volume_test_only
      DB_SSLMODE: disable
      JWT_SECRET: $taskJwt
      # Nunca llamar a las APIs públicas durante la prueba (rate limits de OSRM e IDE)
      ROUTING_URL: http://127.0.0.1:9
      IDE_GEOCODE_URL: http://127.0.0.1:9/geocode
      BALANZAS_URL: http://127.0.0.1:9
    ports:
      - '127.0.0.1:${Port}:8080'
    depends_on:
      db:
        condition: service_healthy
volumes:
  dbdata:
"@ | Set-Content -LiteralPath $taskCompose -Encoding UTF8

try {
    if (-not $SkipBuild) {
        docker build --tag carga-volume-test:local $taskRoot
        if ($LASTEXITCODE -ne 0) { throw 'Docker build failed.' }
    }
    docker compose -p $taskProject -f $taskCompose up -d
    if ($LASTEXITCODE -ne 0) { throw 'Could not start the disposable volume environment.' }
    $taskDatabase = (docker compose -p $taskProject -f $taskCompose ps -q db).Trim()
    $taskApp = (docker compose -p $taskProject -f $taskCompose ps -q app).Trim()
    if ($taskDatabase -notmatch '^[a-f0-9]{12,64}$' -or $taskApp -notmatch '^[a-f0-9]{12,64}$') {
        throw 'Missing volume test containers.'
    }

    $taskBaseUrl = "http://127.0.0.1:$Port/carga-uy/api"
    $taskReady = $false
    for ($attempt = 0; $attempt -lt 180; $attempt++) {
        try {
            $taskHealth = Invoke-RestMethod "$taskBaseUrl/health" -TimeoutSec 3
            if ($taskHealth.status -eq 'UP') { $taskReady = $true; break }
        } catch { }
        Start-Sleep -Milliseconds 1000
    }
    if (-not $taskReady) { throw 'WildFly did not become healthy.' }

    $taskRunnerArgs = @($RunnerArgs -split '\s+' | Where-Object { $_ })
    python (Join-Path $taskRoot 'tests/volume/volume_test.py') `
        --base-url $taskBaseUrl --db-container $taskDatabase --app-container $taskApp `
        --levels $Levels --ingest-rates $IngestRates --out-dir $OutDir @taskRunnerArgs
    if ($LASTEXITCODE -ne 0) { throw 'Volume test failed.' }
    $taskSucceeded = $true
    Write-Output "Resultados: $(Join-Path $OutDir 'volumen.md')"
    if ($KeepRunning) {
        Write-Output "API: $taskBaseUrl"
        Write-Output "Stop: docker compose -p $taskProject -f `"$taskCompose`" down -v"
    }
} finally {
    $null = New-Item -ItemType Directory -Path $OutDir -Force
    Start-Process -FilePath docker -NoNewWindow -Wait `
        -ArgumentList @('compose', '-p', $taskProject, '-f', "`"$taskCompose`"", 'logs', '--no-color', 'app') `
        -RedirectStandardOutput (Join-Path $OutDir 'app.log') -RedirectStandardError (Join-Path $OutDir 'app-stderr.log')
    if (-not ($KeepRunning -and $taskSucceeded)) {
        docker compose -p $taskProject -f $taskCompose logs --tail 40 app
        docker compose -p $taskProject -f $taskCompose down -v
    }
}
