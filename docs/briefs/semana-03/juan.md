# Brief S3 — Juan — Móvil + Pruebas

## Contexto

Tu brief de la semana 2 quedó completo y los arreglos de integración (#28, #29) ya están en `main`. Esta semana te encargás de que la **cadena de habilitación funcione en la app y sea segura**: el chofer recibe mensajes claros cuando se le corta el acceso, la app revalida la sesión, y los casos mínimos del documento de roles quedan cubiertos con tests.

Conocés el código de la app que se toca: el aviso de sesión (M14) y los conflictos (M10) ya están en `MiViajeScreen`, `RoomTripRepository` y `EventSyncer`.

## Pendiente de semanas anteriores

- No queda nada abierto de tus briefs anteriores.
- Seguir probando `main` en Docker después de cada merge, como en la semana 2.

## Tareas

### M15 — Mensajes de acceso en la app (M · 2 pts)
- Si el servidor responde que la cuenta está **desactivada** o que el usuario ya **no es chofer** o no tiene empresa (códigos de U3, Nicolás H, según `docs/api/usuarios.md`), la app muestra un mensaje claro y vuelve al login.
- Los eventos pendientes **no se pierden**: siguen guardados por si se vuelve a habilitar (igual que con un 401 hoy).
- **Terminado:** se desactiva al chofer desde el backoffice y la app lo avisa en el siguiente pedido.

### M16 — Revalidar el acceso (M · 2 pts)
- Al abrir la app y antes de sincronizar, consultar al servidor si la sesión sigue válida (el viaje asignado o un endpoint de "mi usuario" del contrato).
- Integrarlo con el aviso de vencimiento de sesión (M14), sin duplicar mensajes.
- **Terminado:** tests unitarios de cada respuesta (activa, desactivada, sin rol, sin empresa) y prueba en el emulador.

### Q1 — Tests de autorización (L · 3 pts)
- Tests automáticos con los **casos mínimos de prueba** del documento de roles (sección 9):
  - un usuario nuevo no obtiene roles de administrador, funcionario ni responsable manipulando el signup o la API;
  - un responsable de la empresa A no ve ni modifica vehículos, viajes ni choferes de la empresa B;
  - un chofer solo ve su viaje y solo registra eventos sobre él;
  - quitar un rol o desactivar una cuenta corta el acceso aunque el token no haya vencido (U3);
  - un usuario con dos roles usa los dos sin saltarse las reglas de empresa;
  - un responsable o un chofer no acceden a los endpoints del funcionario ni del administrador.
- Donde se pueda, a nivel de EJB (como `ChoferIdempotencyTests`); el resto, como prueba manual en la guía de Nicolás C (Q3).
- **Terminado:** los tests corren en `mvn verify`; si alguno falla, issue o comentario en el PR que corresponda.

## Ramas sugeridas
`feature/mobile-acceso-revocado` · `test/autorizacion`
