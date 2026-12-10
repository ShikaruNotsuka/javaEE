param(
    [ValidateRange(1024, 65535)][int]$Port = 18082,
    [switch]$SkipBuild,
    [switch]$KeepRunning
)

$ErrorActionPreference = 'Stop'
$taskRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$taskProject = 'carga-fisc-test-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$taskDirectory = Join-Path $taskRoot "target/$taskProject"
$null = New-Item -ItemType Directory -Path $taskDirectory -Force
$taskCompose = Join-Path $taskDirectory 'compose.yml'
$taskMigrations = (Join-Path $taskRoot 'supabase/migrations').Replace('\', '/')
$taskJwt = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
$taskPreviousUrl = $env:FISCALIZACION_API_TEST_URL
$taskPreviousDb = $env:FISCALIZACION_API_TEST_DB
$taskSucceeded = $false

@"
services:
  db:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: fiscalizacion_api_test
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: fiscalizacion_test_only
    tmpfs:
      - /var/lib/postgresql/data
    volumes:
      - type: bind
        source: "$taskMigrations"
        target: /docker-entrypoint-initdb.d
        read_only: true
    healthcheck:
      test: [CMD-SHELL, 'pg_isready -U postgres -d fiscalizacion_api_test']
      interval: 2s
      timeout: 3s
      retries: 30
  app:
    image: carga-fiscalizacion-api-test:local
    environment:
      DB_HOST: db
      DB_PORT: '5432'
      DB_NAME: fiscalizacion_api_test
      DB_USER: postgres
      DB_PASSWORD: fiscalizacion_test_only
      DB_SSLMODE: disable
      JWT_SECRET: $taskJwt
      BALANZAS_URL: http://localhost:19999
    ports:
      - '127.0.0.1:${Port}:8080'
    depends_on:
      db:
        condition: service_healthy
"@ | Set-Content -LiteralPath $taskCompose -Encoding UTF8

try {
    if (-not $SkipBuild) {
        docker build --tag carga-fiscalizacion-api-test:local $taskRoot
        if ($LASTEXITCODE -ne 0) { throw 'Docker build failed.' }
    }
    docker compose -p $taskProject -f $taskCompose up -d
    if ($LASTEXITCODE -ne 0) { throw 'Could not start the disposable test environment.' }
    $taskDatabase = (docker compose -p $taskProject -f $taskCompose ps -q db).Trim()
    if ($LASTEXITCODE -ne 0 -or $taskDatabase -notmatch '^[a-f0-9]{12,64}$') { throw 'Missing test database container.' }

    foreach ($seedFile in @(
        'scripts/dev/seed-chofer-demo.sql',
        'scripts/dev/seed-nodes.sql',
        'scripts/dev/seed-fiscalizacion-support.sql',
        'scripts/dev/seed-fiscalizacion.sql'
    )) {
        Get-Content -Raw -Encoding UTF8 (Join-Path $taskRoot $seedFile) |
            docker exec -i $taskDatabase psql -U postgres -d fiscalizacion_api_test -v ON_ERROR_STOP=1
        if ($LASTEXITCODE -ne 0) { throw "Could not load seed file: $seedFile" }
    }

    $taskBaseUrl = "http://localhost:$Port/carga-uy"
    $taskReady = $false
    for ($attempt = 0; $attempt -lt 120; $attempt++) {
        try {
            $taskHealth = Invoke-RestMethod "$taskBaseUrl/api/health" -TimeoutSec 3
            if ($taskHealth.status -eq 'UP') { $taskReady = $true; break }
        } catch { }
        Start-Sleep -Milliseconds 1000
    }
    if (-not $taskReady) { throw 'WildFly did not become healthy.' }
    $env:FISCALIZACION_API_TEST_URL = $taskBaseUrl
    $env:FISCALIZACION_API_TEST_DB = $taskDatabase
    node --test (Join-Path $taskRoot 'tests/integration/fiscalizacion-api.test.cjs')
    if ($LASTEXITCODE -ne 0) { throw 'Fiscalizacion API integration tests failed.' }
    $taskSucceeded = $true
    if ($KeepRunning) {
        Write-Output "Review: $taskBaseUrl/frontoffice/funcionarios/infracciones.html"
        Write-Output "Stop: docker compose -p $taskProject -f `"$taskCompose`" down"
    }
} finally {
    $env:FISCALIZACION_API_TEST_URL = $taskPreviousUrl
    $env:FISCALIZACION_API_TEST_DB = $taskPreviousDb
    if (-not ($KeepRunning -and $taskSucceeded)) {
        docker compose -p $taskProject -f $taskCompose logs --tail 40 app
        docker compose -p $taskProject -f $taskCompose down
    }
}
