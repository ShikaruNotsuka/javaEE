# Briefs semanales

Cada semana tiene una carpeta `semana-NN/` con:

- `_plan.md`: objetivo de la semana, tabla de asignación, dependencias y demo de cierre.
- Un brief por persona (`nombre.md`) con sus tareas.

## Cómo se reparte

- **Por área de punta a punta, no por capa.** Cada tarea termina en algo verificable (endpoint que responde, pantalla que funciona, test que pasa).
- **Roles preferidos:** se respetan, pero cada brief puede incluir algo fuera del rol cuando hace falta destrabar a otros.
- **Lo que destraba a otros va primero:** contratos de API, entidades, migraciones, esqueletos.

## Escala de puntos

| Tamaño | Puntos | Esfuerzo aproximado |
|---|---|---|
| S | 1 | menos de medio día |
| M | 2 | un día |
| L | 3 | dos o tres días |

Si algo supera L, se divide. Objetivo: **6 a 8 puntos por persona por semana**.

## Reglas

- Una rama por tarea (`feature/...`, `fix/...`) y PR a `main`. Ver `CONTRIBUTING.md`.
- "Terminado" = cumple el **criterio de terminado** del brief y está mergeado.
- Al cierre de la semana cada uno marca sus tareas (✅ hecho / ⏳ pasa a la semana siguiente) en su brief.
- Los IDs de tarea tienen prefijo por área: `D` base de datos, `W` web, `B` backend, `M` móvil.
