# Brief S2 — Nicolás Correa — Móvil

## Contexto

La app del chofer funciona de punta a punta contra el backend real con el login interno. Esta semana el chofer va a poder entrar con **Usuario gub.uy** (CU-01), como pide la letra. Además, con las versiones actuales de Android Studio el proyecto no sincroniza sin configurar a mano un JDK viejo, y falta la foto del incidente (CU-06).

## Tareas

### M7 — Gradle y JDK actuales (M · 2 pts)
- Actualizar Gradle, AGP y Kotlin para que el proyecto sincronice con el JDK de Android Studio sin configurar nada a mano; agregar `gradle-wrapper.jar` y los scripts `gradlew`. Si se vuelve a KSP para Room, su versión tiene que coincidir con la de Kotlin.
- **Terminado:** un Android Studio recién instalado sincroniza y compila; `./gradlew testDebugUnitTest` pasa.

### G4 — Login con gub.uy en la app (L · 3 pts)
- Botón **"Ingresar con gub.uy"** que abre en el navegador del sistema (Custom Tab o AppAuth) `/carga-uy/api/auth/gubuy/login?client=app`, según `docs/auth-gubuy.md` (Nicolás H, día 1).
- El backend devuelve nuestro token por deep link `cargauy://login?...`: registrar el intent-filter, guardar el token con el `TokenStore` cifrado actual y seguir igual que el login interno. **El `client_secret` nunca va en la app.**
- En el emulador: `adb reverse tcp:8080 tcp:8080` (gub.uy solo vuelve a `localhost:8080`). Documentarlo en el README de `carga-mobile`.
- Si el usuario no tiene rol `DRIVER`, mostrar el mismo mensaje que hoy.
- **Terminado:** con un usuario de prueba de ID Uruguay (con rol `DRIVER` asignado por script) se entra a la app y se ve el viaje; el login interno sigue funcionando.

### M8a — Foto del incidente en el dispositivo (M · 2 pts)
- En "Incidente en ruta", sacar o elegir una foto (CameraX o el selector del sistema), comprimirla y guardarla junto al evento; mostrarla en el detalle.
- La **subida al servidor (M12)** pasa a la semana 3; dejar la foto marcada como pendiente de subir.
- **Terminado:** registrar un incidente con foto en modo avión; la foto queda guardada y asociada al evento después de cerrar y abrir la app.

## Ramas sugeridas
`chore/mobile-gradle` · `feature/mobile-gubuy` · `feature/mobile-foto-incidente`
