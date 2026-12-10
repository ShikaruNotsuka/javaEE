#!/usr/bin/env bash
set -e

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

if ! docker info >/dev/null 2>&1; then
    echo "ERROR: Docker no está en ejecución. Por favor inicia Docker y vuelve a intentar." >&2
    exit 1
fi

if [ ! -f .env ] && [ -f .env.example ]; then
    echo "Creando .env a partir de .env.example..."
    cp .env.example .env
fi

if [ -f .env ]; then
    CURRENT_SECRET="$(grep -E '^JWT_SECRET=' .env 2>/dev/null | tail -n 1 | cut -d= -f2- | tr -d "\"' \r")"
    if [ "${#CURRENT_SECRET}" -lt 32 ]; then
        SECRET="$(head -c 48 /dev/urandom | base64 | tr -d '\n\r')"
        if grep -qE '^JWT_SECRET=' .env 2>/dev/null; then
            sed "s|^JWT_SECRET=.*$|JWT_SECRET=${SECRET}|" .env > .env.tmp && mv .env.tmp .env
        else
            printf "\n# Generado automaticamente por docker-start.sh\nJWT_SECRET=%s\n" "$SECRET" >> .env
        fi
        echo "Se generó y configuró automáticamente JWT_SECRET en .env."
    fi
fi

echo "Iniciando contenedores de carga.uy (docker compose up -d --build)..."
docker compose up -d --build

# Puertos publicados: los de .env si existen, si no los valores por defecto del compose
env_port() {
    local value
    value="$(grep -E "^$1=" .env 2>/dev/null | tail -n 1 | cut -d= -f2- | tr -d "\"' \r")"
    echo "${value:-$2}"
}
APP_HTTP_PORT="$(env_port APP_HTTP_PORT 8080)"
APP_MGMT_PORT="$(env_port APP_MGMT_PORT 9990)"
BROKER_UI_HOST_PORT="$(env_port BROKER_UI_HOST_PORT 15672)"
MOCKS_HOST_PORT="$(env_port MOCKS_HOST_PORT 8081)"
DB_HOST_PORT="$(env_port DB_HOST_PORT 5432)"

echo ""
echo "============================================================"
echo "  Plataforma carga.uy iniciada con éxito en Docker"
echo "============================================================"
echo "  [FRONTOFFICE WEB]"
echo "  * Login Frontoffice:            http://localhost:${APP_HTTP_PORT}/carga-uy/"
echo "  * Vehículos (RESPONSIBLE):      http://localhost:${APP_HTTP_PORT}/carga-uy/vehiculos.html"
echo "  * Viajes (RESPONSIBLE):         http://localhost:${APP_HTTP_PORT}/carga-uy/viajes.html"
echo "  * Nueva Guía (RESPONSIBLE):     http://localhost:${APP_HTTP_PORT}/carga-uy/nueva-guia.html"
echo "  * Choferes (RESPONSIBLE - W11): http://localhost:${APP_HTTP_PORT}/carga-uy/choferes.html"
echo "  * Bandeja Empresas (OFFICIAL):  http://localhost:${APP_HTTP_PORT}/carga-uy/frontoffice/funcionarios/index.html"
echo "  * Registrar Empresa (Ciudadano):http://localhost:${APP_HTTP_PORT}/carga-uy/frontoffice/ciudadanos/mi-empresa.html"
echo ""
echo "  [BACKOFFICE INTERNO - W12]"
echo "  * Login Backoffice:             http://localhost:${APP_HTTP_PORT}/carga-uy/backoffice/"
echo "  * Usuarios y Roles (ADMIN):     http://localhost:${APP_HTTP_PORT}/carga-uy/backoffice/administradores/index.html"
echo "  * Auditoría (ADMIN):            http://localhost:${APP_HTTP_PORT}/carga-uy/backoffice/administradores/auditoria.html"
echo "  * Autoridades (AUTHORITY):      http://localhost:${APP_HTTP_PORT}/carga-uy/backoffice/autoridades/index.html"
echo ""
echo "  [SERVICIOS E INFRAESTRUCTURA]"
echo "  * Health Check API:             http://localhost:${APP_HTTP_PORT}/carga-uy/api/health"
echo "  * Consola WildFly:              http://127.0.0.1:${APP_MGMT_PORT}/"
echo "  * Broker RabbitMQ UI:           http://localhost:${BROKER_UI_HOST_PORT}/ (admin / admin)"
echo "  * Panel Web de Mocks:           http://localhost:${MOCKS_HOST_PORT}/ (/balanza, /tracking, /pdi)"
echo "  * Health Check Mocks:           http://localhost:${MOCKS_HOST_PORT}/health"
echo "  * PostgreSQL (carga-db):        localhost:${DB_HOST_PORT} (postgres / postgres)"
echo "============================================================"
echo "  Documentación de endpoints y páginas: docs/ENDPOINTS.md | docs/PAGES.md"
echo "============================================================"
echo ""
