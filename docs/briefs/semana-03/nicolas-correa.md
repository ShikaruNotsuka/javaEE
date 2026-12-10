# Brief S3 — Nicolás Correa — Web + Revisión

## Contexto

Con gub.uy en pausa, esta semana te encargás de que **cada rol entre a lo suyo** en la web: el login interno del backoffice y la estructura común con menú por rol. Además armás la pantalla de **choferes del responsable**, revisás las APIs nuevas del backend y preparás la guía y la prueba de la demo. La parte de la app (mensajes cuando se corta el acceso) la toma Juan.

## Pendiente de semanas anteriores (terminar primero)

- **PR #26 — Foto del incidente (M8a):** actualizar la rama con `main` (ahora usa Gradle 9.1, Kotlin 2.2.20 y KSP 2.2.20-2.0.4; ver #28), terminar la validación y mergear. La subida al servidor (M12) sigue para más adelante.
- **PR #25 — gub.uy en la app (G4):** en pausa. Actualizarlo con `main` para que no quede viejo; no hace falta mergearlo esta semana.

## Tareas

### W12 — Login del backoffice y menú por rol (M · 2 pts) — ⚠️ primero de la semana
- Login interno del **backoffice** (CU-17) en `carga-web/src/main/webapp/backoffice/`, separado del frontoffice: una sesión de frontoffice no da acceso al backoffice.
- Estructura común (layout y guard) que muestra solo el menú del rol: administrador → backoffice; autoridad → backoffice sin opciones por ahora; funcionario → solicitudes y empresas; responsable → vehículos, viajes y choferes; usuario sin roles → "Registrar mi empresa".
- Según `docs/api/usuarios.md` (Nicolás H, día 1). Mateo (W8) y Lucas (W9, W10, W13) usan esta estructura: subirla lo antes posible.
- **Terminado:** cada usuario de los datos de prueba (D5) entra y ve solo lo suyo; poner a mano la URL de otro rol redirige o muestra "sin permiso".

### W11 — Choferes del responsable (M · 2 pts)
- Pantalla **Choferes** en el panel de la empresa: listado, **vincular** un chofer por cédula y **desvincular**, con los errores del servidor (ya pertenece a otra empresa, tiene un viaje sin terminar).
- Consume U5 de Dámaso según `docs/api/empresas.md`; mientras tanto, modo demo. Agregar la opción al menú.
- **Terminado:** el chofer vinculado aparece en el selector de la nueva guía y puede entrar a la app.

### Q3 — Revisión de las APIs, prueba de punta a punta y guía (L · 3 pts)
- **Revisión:** los PRs de U2 y U3 (Nicolás H) y de U4, U5 y U6 (Dámaso) contra los contratos: probarlos en Docker, revisar que la autorización esté en el EJB y que todo quede en la auditoría. Coordinar con Juan: sus tests de autorización (Q1) cubren los mismos endpoints.
- **Prueba de punta a punta:** recorrer en Docker y el emulador la demo de cierre completa, del administrador al chofer, y anotar el resultado.
- **Guía de pruebas de la semana 3** (como la de la semana 2): preparación, tabla de usuarios de prueba por rol y qué ve cada uno (D5 de Mateo; si no está, armarlos con el signup y la API) y los pasos de la demo.
- **Terminado:** cada PR con su revisión publicada; guía en PDF para el grupo; demo del 4/11 probada.

## Si da el tiempo: mocks de nodos periféricos (sin puntos)

Después de W12 y W11. Adelanta B10 (tracking) y B11 (balanzas con modo degradado), que vienen la semana próxima. Va en `mocks/`, así que no choca con nadie.

**Lo que ya hay:** `mocks/server.py` (contenedor `carga-mocks`, puerto 8081) con pesajes fijos de balanzas (`GET /balanzas/pesajes`), la PDI por SOAP y una simulación de caída (`POST /control/toggle-outage` → 503). No hay simulador de tracking ni nada de nodos.

**Antes de programar:**
1. **Contrato con Dámaso** (dueño de B10 y B11): `docs/api/nodos-perifericos.md` con qué manda cada nodo (balanza y tracking), con qué identificador de nodo y vehículo, cada cuánto, unidades y qué pasa cuando se cae. Dejar escrito quién inicia la comunicación: hoy el central le pregunta a la balanza (encaja con el modo degradado); el tracking publica posiciones en el broker.
2. **Esperar la decisión de mensajería (B9 de Dámaso)** antes del simulador de tracking: no es lo mismo publicar en RabbitMQ (ya está en el compose) que en JMS de WildFly (lo que eligió el spike).

**Cómo armarlo:**
- Un módulo por tipo de nodo: `balanza.py` (lo actual, con demora y porcentaje de errores configurables), `tracking.py` (posiciones a lo largo de la ruta de un viaje cada N segundos, publicadas en el broker) y `pdi.py` (lo actual).
- Configuración por variables de entorno (frecuencia, cantidad de vehículos, porcentaje de errores): el simulador de tracking sirve también para la prueba de performance.
- Nodos identificados con los `peripheral_node` de los datos de prueba (tipo `SCALE` o `TRACKING`), para que lo que mandan se pueda guardar en `weighing` y `tracking_position`.
- Campos del JSON en inglés (decisión del equipo; hoy el mock usa `matricula`, `peso_medido_kg`, etc.) y la unidad que se acuerde (kg o toneladas, decisión pendiente).
- README en `mocks/` con cómo correr cada simulador.
- El alta de nodos desde el backoffice del administrador (lo pide el documento de roles) queda para la semana 4, junto con B10 y B11.

## Ramas sugeridas
`feature/mobile-foto-incidente` · `feature/backoffice-login` · `feature/web-choferes` · `docs/guia-semana-03` · `feature/mocks-nodos`
