# Descargos

## Decisión

Al registrar un caso nuevo se fija su estado en `IN_RESPONSE_PERIOD` y su vencimiento con el parámetro `DEFENSE_PERIOD_DAYS` vigente. El valor inicial es **10 días corridos**, un valor propuesto porque la letra no indica un número; administración puede ajustarlo entre 1 y 365 días enteros. Los cambios se aplican a casos nuevos, sin acortar ni prolongar plazos ya establecidos. La migración 000010 fija diez días desde la detección para casos anteriores sin plazo y aún abiertos; puede dejarlos vencidos si son antiguos.

El responsable puede presentar un texto por caso, únicamente para vehículos de su empresa y mientras el plazo está vigente. El EJB bloquea el caso durante presentación y resolución, registra la actuación y conserva el descargo. La confirmación se rechaza si el plazo sigue abierto y no hay descargo; se permite desestimar. No se elimina la evidencia ni se modifica la auditoría histórica.


## Uso y límites

- `GET /api/inspection-cases` y `GET /api/inspection-cases/{id}` filtran por empresa para RESPONSIBLE.
- `POST /api/inspection-cases/{id}/defense`, con rol RESPONSIBLE y cuerpo `{"content":"..."}` (1 a 10.000 caracteres), devuelve el detalle actualizado. Devuelve 409 si venció el plazo, ya existe descargo o el caso fue resuelto; otro responsable recibe 403.

## Verificacion reproducible

Con Docker Desktop iniciado y Node.js instalado, ejecutar `powershell -ExecutionPolicy Bypass -File scripts/test-semana06.ps1`. El script construye las imagenes, crea una base temporal con migraciones y datos de prueba, verifica los descargos por HTTP y retira sus contenedores. No utiliza los volumenes de desarrollo. `-SkipBuild` reutiliza las imagenes de pruebas ya construidas.

Para una base existente, aplicar la migracion 000010 con el procedimiento del equipo. No ejecutar `docker compose down -v` sobre datos que se quieran conservar.
