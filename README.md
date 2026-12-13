# HotelGo — Sistema de Gestión de Taxistas

Sistema web independiente que gestiona el registro, aprobación y calificación de los taxistas que prestan el servicio de traslado hotel-aeropuerto de **HotelGo**. Expone una **API REST** para que la app móvil principal ([HotelGo](https://github.com/Bearserker10029/HotelGo)) consulte taxistas disponibles, su estado y su valoración — la app móvil **nunca** accede a esta base de datos directamente.

> **Guías actualizadas:** para levantar el sistema (local y nube) y ver su estado → [`docs/GUIA_DESPLIEGUE_Y_ESTADO.md`](docs/GUIA_DESPLIEGUE_Y_ESTADO.md) ·
> para probarlo de punta a punta → [`docs/PLAN_DE_PRUEBAS.md`](docs/PLAN_DE_PRUEBAS.md) ·
> flujo de los taxistas y cómo la app móvil usa la API → [`docs/FLUJO_TAXISTAS_Y_API_MOVIL.md`](docs/FLUJO_TAXISTAS_Y_API_MOVIL.md). Lo que sigue es la introducción original.

## Stack

- Java 17 + Spring Boot 4
- Spring Data JPA + MySQL
- Maven

## Cómo correrlo en local

1. Levanta MySQL con Docker (o usa tu propia instancia local en el puerto 3306):
   ```bash
   docker compose up -d
   ```
2. Corre la aplicación:
   ```bash
   ./mvnw spring-boot:run
   ```
   Por defecto conecta a `localhost:3306/hotelgo_taxi` con usuario `root` / contraseña `root` (ver `application.properties` — todo configurable por variables de entorno `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT`).
3. La API queda disponible en `http://localhost:8080/api/...`

## Base de datos

No es un archivo que "abres" — es una instancia de **MySQL** que corre en un contenedor Docker definido en [`docker-compose.yml`](docker-compose.yml) (usuario `root`, contraseña `root`, base `hotelgo_taxi`, puerto `3306`). Al correr la app por primera vez, Spring Boot crea las tablas automáticamente leyendo las entidades Java (`spring.jpa.hibernate.ddl-auto=update` en `application.properties`).

Para revisar el esquema sin correr nada:

- [`db/schema.sql`](db/schema.sql) — DDL de referencia (`CREATE TABLE` de `taxistas` y `calificaciones`, con sus claves foráneas e índices)
- [`db/seed.sql`](db/seed.sql) — DML con datos de prueba (3 taxistas + calificaciones de ejemplo)

Para levantar la base con estos datos de prueba manualmente (sin correr la app):

```bash
docker compose up -d
docker exec -i $(docker compose ps -q mysql) mysql -uroot -proot --default-character-set=utf8mb4 < db/schema.sql
docker exec -i $(docker compose ps -q mysql) mysql -uroot -proot --default-character-set=utf8mb4 < db/seed.sql
```

## Estructura del proyecto

```
src/main/java/com/hotelgo/taxiservice/
├── taxista/
│   ├── Taxista.java              # Entidad JPA
│   ├── Calificacion.java         # Entidad JPA (valoraciones)
│   ├── TipoDocumento.java        # Enum
│   ├── EstadoTaxista.java        # Enum (PENDIENTE / HABILITADO / DESHABILITADO)
│   ├── TaxistaRepository.java
│   ├── CalificacionRepository.java
│   ├── TaxistaService.java       # Reglas de negocio
│   ├── TaxistaController.java    # Endpoints REST
│   └── dto/                      # Lo que realmente viaja por la API
└── common/
    ├── ResourceNotFoundException.java
    └── ApiExceptionHandler.java  # Respuestas de error consistentes
```

## API

Ver [API.md](API.md) para el contrato completo de endpoints (lo que necesita saber el equipo de la app móvil para integrarse).

## Por qué es un repo separado del de la app móvil

Ver la decisión documentada en `HotelGo/docs/arquitectura_rol_cliente.md` del otro repo — en resumen: son dos sistemas con stacks, ciclos de despliegue y bases de datos completamente independientes, que solo se comunican por este contrato REST.

Pasos en IntelliJ
En esa misma ventana de Run/Debug Configurations, haz clic en el botón "Modify options"
En el menú desplegable, marca la casilla "Environment variables"
```
DB_HOST=localhost;DB_PORT=3306;DB_NAME=hotelgo_taxi;DB_USER=root;DB_PASSWORD=root
```