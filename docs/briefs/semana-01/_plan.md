# Semana 1 (14 – 19 oct) — Prototipo de Arquitectura

**Entrega:** Prototipo de Arquitectura, lunes 19 de octubre.

## Objetivo

Un flujo funcionando de punta a punta que atraviese web, backend, base y móvil:

> El **responsable** de la empresa da de alta un vehículo, crea una guía y asigna el viaje a un chofer desde la **web** → el **chofer** ve el viaje en la **app Android** (emulador) → registra "inicio de viaje" **sin conexión** → al recuperar la red el evento se **sincroniza** y queda en la base **una sola vez**.

Más un spike de la mensajería de tracking (base de la integración asincrónica).

## Asignación

| Persona | Rol | Tareas | Puntos |
|---|---|---|---|
| Mateo | Web + BD | D1 Entidades JPA · D2 Migración estado/seed · W1 Pantalla nueva guía + asignar | 7 |
| Lucas | Web + BD | W2 Estructura del front autenticado · W3 ABM vehículos · W4 Listado de viajes | 7 |
| Nicolás Hernández | Back | B1 Autenticación por token · B2 API vehículos · B3 API guías y viajes | 7 |
| Dámaso | Back | B4 API chofer: viaje asignado · B5 API chofer: eventos idempotentes · B6 Spike mensajería | 7 |
| Nicolás Correa | Móvil | M1 Esqueleto de la app · M2 Login · M3 Pantallas viaje y evento | 6 |
| Juan | Móvil | M4 Base local (Room) · M5 Viaje disponible sin conexión · M6 Sincronización de eventos | 7 |

## Dependencias (qué hacer primero)

| Tarea | Necesita | Acuerdo |
|---|---|---|
| B2, B3, B4, B5 | **D1** (entidades) | Mateo sube D1 el **martes 14/miércoles 15** |
| M2, B4/B5 desde la app | **B1** (token) | Nicolás H publica el formato del token y del login el **día 1** |
| M3, M5, M6 | **Contrato API chofer** (parte de B4) | Dámaso publica `docs/api/chofer.md` el **día 1**, revisado por Juan y Nicolás C |
| M4, M5, M6 | **M1** (esqueleto) | Nicolás C sube M1 el **día 1** |
| W3, W4, W1 | B2, B3 | Mientras tanto, el front trabaja con datos de prueba |
| W2 | B1 | Lucas coordina con Nicolás H el cambio de `auth.js` a token |

## Fuera de alcance esta semana

Usuario gub.uy real (se usa el login propio) · fiscalización · balanzas · PDI/SOAP · contenedores y pipeline de GitLab · política de conflictos (se documenta en semana 2).

## Demo de cierre (domingo 18)

1. Web: login como responsable → alta de vehículo → nueva guía asignada al chofer demo.
2. Emulador: login como chofer → ve el viaje → modo avión → "Iniciar viaje".
3. Se quita el modo avión → el evento llega → en Supabase hay **una** fila en `trip_event`.
4. Spike: publicar un mensaje de tracking y verlo procesado en el log de WildFly.
