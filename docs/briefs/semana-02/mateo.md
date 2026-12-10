# Brief S2 — Mateo — Web + Base de datos

## Contexto

Tus entidades de la semana 1 son las más completas, pero en `main` entraron otras (de la rama de Dámaso) y chocan en 4 archivos. Esta semana las unificás, dejás datos de demo que funcionen con el login real y armás el modelo de la fiscalización, que es la base de la semana 3.

## Tareas

### D1' — Entidades unificadas (M · 2 pts) — ⚠️ primer PR de la semana
- **Qué:** actualizar tu rama con `main` y quedarte con una sola versión de `Guide`, `Trip`, `TripEvent` y `Vehicle`. Sumar lo que falta (`Company`, `CompanyMembership`, etc.).
- **Regla:** **aditivo**. No renombrar ni borrar campos o clases que ya usan `ChoferBean` y `AuthenticationBean`. El estado del viaje hoy se calcula a partir de los eventos (`@Transient`): no cambiarlo sin acordarlo.
- **Terminado:** PR mergeado (idealmente martes o miércoles), `mvn verify` OK y el backend despliega en Docker; la app del chofer sigue funcionando (`GET /api/chofer/viaje-asignado` responde 200).
- **Quién lo usa:** Dámaso arma B3 (guías y viajes) sobre estas entidades; si D1' se atrasa, él agrega a las de `main` lo que necesite y vos actualizás tu rama después.

### D2' — Datos de demo (M · 2 pts)
- **Qué:** ampliar `scripts/dev/seed-chofer-demo.sql` (o un script nuevo en `scripts/dev/`) con una empresa, un responsable, dos choferes, dos vehículos y algunas guías y viajes en distintos estados.
- **Contraseñas:** nada en texto plano. Generar el hash registrando el usuario con `POST /api/auth/signup` en Docker y copiar `password_hash` al script (anotar la contraseña de desarrollo en un comentario).
- **Es un script de desarrollo, no una migración** (no tiene que llegar a Supabase ni a producción).
- **Terminado:** con la base de Docker recién creada, el script corre sin errores, se puede correr dos veces sin duplicar, y se puede entrar en la web y en la app con esos usuarios.

### D3 — Modelo de fiscalización y auditoría (L · 3 pts)
- **Qué:** nueva migración en `supabase/migrations/` (PostgreSQL estándar, sin nada exclusivo de Supabase) y sus entidades:
  - **Parámetros de fiscalización** (umbrales configurables sin redesplegar: tolerancia de carga, criterio de desvío, umbral de agregación): clave, valor, unidad, vigencia y quién lo cambió.
  - Entidades JPA para `inspection_case`, `inspection_resolution`, `defense_statement` e `inspection_case_action`.
  - **Pista de auditoría de solo agregado:** un trigger que impida `UPDATE` y `DELETE` en `inspection_case_action` (la letra pide que los registros de auditoría no se puedan modificar ni eliminar).
- **Terminado:** la migración corre en una base de Docker nueva; un `update` o `delete` sobre las acciones falla; las entidades despliegan.

## Ramas sugeridas
`feature/entidades-unificadas` · `feature/datos-demo` · `feature/modelo-fiscalizacion`
