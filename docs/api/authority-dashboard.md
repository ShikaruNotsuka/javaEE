# Contrato de API: dashboard de autoridad

## Acceso

Los endpoints requieren un JWT vigente con el rol `AUTHORITY`. Un usuario autenticado con otro rol recibe `403 Forbidden`. El rol se valida en REST y nuevamente en el servicio EJB.

## Indicadores

`GET /api/authority/dashboard`

Devuelve empresas activas, vehículos con permiso e ITV vigentes, viajes agrupados por mes para los últimos 12 meses, volumen de carga agrupado por rubro e infracciones detectadas/confirmadas por tipo. La tasa de confirmación es `confirmadas / detectadas`, entre 0 y 1, y vale 0 cuando no hay detecciones.

## Exportación

`GET /api/authority/dashboard/export.csv`

Devuelve los mismos indicadores como `text/csv; charset=utf-8` con nombre de archivo `dashboard-autoridad.csv`.

## Datos de desarrollo

En una base local con las migraciones aplicadas, ejecutar `scripts/dev/seed-chofer-demo.sql`, `scripts/dev/seed-nodes.sql`, `scripts/dev/seed-fiscalizacion-support.sql` y luego `scripts/dev/seed-fiscalizacion.sql`, en ese orden. El último script se puede repetir y carga únicamente vehículos, viajes, pesajes y posiciones para CU-08, CU-09 y CU-10. El script de soporte crea el usuario `autoridad@demo.carga.uy` (contraseña de desarrollo: `Demo1234`) y los datos auxiliares necesarios. Para crear los casos, autenticarse con un rol permitido y ejecutar `POST /api/inspection-cases/evaluate`.
