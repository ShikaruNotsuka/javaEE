#!/usr/bin/env bash
set -e

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

if [ "$1" == "--volumes" ] || [ "$1" == "-v" ]; then
    echo "Deteniendo contenedores y eliminando volúmenes..."
    docker compose down -v
else
    echo "Deteniendo contenedores de carga.uy..."
    docker compose down
fi
echo "Contenedores detenidos correctamente."
