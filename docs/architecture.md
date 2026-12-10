# Arquitectura inicial

## Monorepo

El laboratorio usa un único repositorio y un único reactor Maven.

### carga-common

Contratos compartidos entre módulos. No contiene implementación de negocio.

### carga-ejb

Contiene EJB, JPA y servicios de negocio. El `persistence.xml` utiliza el datasource administrado por WildFly:

```text
java:jboss/datasources/CargaDS
```

### carga-web

Contiene el módulo Web y los endpoints REST. El contexto dentro del EAR es:

```text
/carga-uy
```

### carga-ear

Empaqueta `common`, `ejb` y `web` en un único EAR desplegable.

### carga-mobile

Aplicación Android del chofer (fuera del reactor Maven; compilada con Gradle). Consume los endpoints REST de `carga-web` (`/carga-uy/api/...`) con arquitectura *Offline-First* mediante **Retrofit/OkHttp**, **Room** y **WorkManager** (ver [`docs/TREE_MOBILE.md`](TREE_MOBILE.md) y [`docs/TECNOLOGIAS_MOBILE.md`](TECNOLOGIAS_MOBILE.md)).

## Base de datos

El flujo de acceso es:

```text
carga-web
    ↓
carga-ejb
    ↓
CargaDS (WildFly)
    ↓
PostgreSQL
```

El frontend no debe almacenar credenciales de PostgreSQL ni conectarse directamente a la base.

## Configuración

Los secretos se mantienen fuera del repositorio en `.env`. WildFly recibe esas variables y el datasource conserva referencias a ellas.

## Migraciones

Los cambios estructurales de la base deben agregarse como nuevos archivos dentro de `supabase/migrations/`.

No editar una migración que ya haya sido aplicada en la base compartida. Crear una migración nueva.
