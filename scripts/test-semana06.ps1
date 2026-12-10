param([ValidateRange(1024, 65535)][int]$Port = 18129, [switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$taskRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$taskProject = 'carga-s6-test-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$taskDir = Join-Path $taskRoot "target/$taskProject"
$null = New-Item -ItemType Directory -Path $taskDir -Force
$taskCompose = Join-Path $taskDir 'compose.yml'
$taskMigrations = (Join-Path $taskRoot 'supabase/migrations').Replace('\', '/')
$taskJwt = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
$taskPrevious = @{}
foreach ($name in 'MONITORING_API_TEST_URL','MONITORING_API_TEST_DB','MOCKS_API_TEST_CONTAINER','APP_API_TEST_CONTAINER') {
  $taskPrevious[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
@"
services:
  db:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: monitoring_api_test
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: local_test_only
    tmpfs:
      - /var/lib/postgresql/data
    volumes:
      - type: bind
        source: "$taskMigrations"
        target: /docker-entrypoint-initdb.d
        read_only: true
    healthcheck:
      test: [CMD-SHELL, 'pg_isready -U postgres -d monitoring_api_test']
      interval: 2s
      timeout: 3s
      retries: 30
  mock-scale:
    image: carga-semana06-mock-test:local
    environment:
      SCALE_CLIENT_KEY: local_test_key
  app:
    image: carga-semana06-api-test:local
    environment:
      DB_HOST: db
      DB_PORT: '5432'
      DB_NAME: monitoring_api_test
      DB_USER: postgres
      DB_PASSWORD: local_test_only
      DB_SSLMODE: disable
      JWT_SECRET: $taskJwt
      SCALE_CLIENT_KEY: local_test_key
    ports:
      - '127.0.0.1:${Port}:8080'
    depends_on:
      db:
        condition: service_healthy
      mock-scale:
        condition: service_started
"@ | Set-Content -LiteralPath $taskCompose -Encoding UTF8
try {
  if (-not $SkipBuild) {
    docker build -t carga-semana06-api-test:local $taskRoot
    if ($LASTEXITCODE -ne 0) { throw 'App build failed.' }
    docker build -t carga-semana06-mock-test:local (Join-Path $taskRoot 'mocks')
    if ($LASTEXITCODE -ne 0) { throw 'Mock build failed.' }
  }
  docker compose -p $taskProject -f $taskCompose up -d
  if ($LASTEXITCODE -ne 0) { throw 'Could not start disposable environment.' }
  $env:MONITORING_API_TEST_DB = (docker compose -p $taskProject -f $taskCompose ps -q db).Trim()
  $env:MOCKS_API_TEST_CONTAINER = (docker compose -p $taskProject -f $taskCompose ps -q mock-scale).Trim()
  $env:APP_API_TEST_CONTAINER = (docker compose -p $taskProject -f $taskCompose ps -q app).Trim()
  if ($env:MONITORING_API_TEST_DB -notmatch '^[a-f0-9]{12,64}$') { throw 'Missing disposable database.' }
  Get-Content -Raw -Encoding UTF8 (Join-Path $taskRoot 'tests/integration/semana06-setup.sql') |
    docker exec -i $env:MONITORING_API_TEST_DB psql -U postgres -d monitoring_api_test -v ON_ERROR_STOP=1
  if ($LASTEXITCODE -ne 0) { throw 'Could not create fixtures.' }
  $env:MONITORING_API_TEST_URL = "http://localhost:$Port/carga-uy"
  $ready = $false
  for ($i = 0; $i -lt 120; $i++) {
    try { if ((Invoke-RestMethod "$env:MONITORING_API_TEST_URL/api/health" -TimeoutSec 3).status -eq 'UP') { $ready = $true; break } } catch { }
    Start-Sleep -Milliseconds 1000
  }
  if (-not $ready) { throw 'WildFly did not become healthy.' }
  node --test (Join-Path $taskRoot 'tests/integration/defense-api.test.cjs')
  if ($LASTEXITCODE -ne 0) { throw 'Integration tests failed.' }
} finally {
  foreach ($name in $taskPrevious.Keys) { [Environment]::SetEnvironmentVariable($name, $taskPrevious[$name], 'Process') }
  docker compose -p $taskProject -f $taskCompose down
}
