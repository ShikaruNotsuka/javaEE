# API de fiscalización de vehículos (CU-21)

## Acceso

`GET /api/inspection/vehicles` requiere un JWT vigente con rol `OFFICIAL`. El rol se valida en REST y nuevamente en el servicio EJB. Los responsables y demás roles reciben `403 Forbidden`.

## Listado

```http
GET /carga-uy/api/inspection/vehicles?companyId=12&sort=permitEnd:asc
```

`companyId` es opcional; si se omite, se listan vehículos de todas las empresas. `sort` admite `company`, `plate`, `permitStart`, `permitEnd`, `status`, `itv` y `openCases`, con `:asc` o `:desc`. Por defecto ordena por empresa ascendente; en empates se usa la matrícula y el identificador. El orden se resuelve en JPQL.

La respuesta es una lista, también vacía cuando no hay vehículos:

```json
[
  {
    "id": 9,
    "companyId": 4,
    "companyName": "Transportes Demo S.A.",
    "licensePlate": "FISC 0901",
    "vehicleStatus": "PERMIT_VALID",
    "permitStartOn": "2026-01-01",
    "permitExpiresOn": "2027-01-01",
    "itvExpiresOn": "2025-10-15",
    "itvValid": false,
    "openCaseCount": 1
  }
]
```

`vehicleStatus` se deriva del período: `PERMIT_NOT_STARTED`, `PERMIT_VALID` o `PERMIT_EXPIRED`. La fecha de vencimiento se considera válida durante todo el día en `America/Montevideo`; `itvValid` informa la ITV por separado. Los casos abiertos son los estados `DETECTED`, `NOTIFIED` e `IN_RESPONSE_PERIOD`.

La pantalla `frontoffice/funcionarios/fiscalizacion.html` permite agrupar por empresa y enlaza cada vehículo con los casos filtrados por `vehicleId` en la bandeja de infracciones.
