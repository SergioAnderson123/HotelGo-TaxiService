# HotelGo — Sistema de Gestión de Taxistas

Sistema web independiente que gestiona el registro, aprobación y calificación de los taxistas que prestan el servicio de traslado hotel-aeropuerto de **HotelGo**. Expone una **API REST** para que la app móvil principal ([HotelGo](https://github.com/Bearserker10029/HotelGo)) consulte taxistas disponibles, su estado y su valoración — la app móvil **nunca** accede a esta base de datos directamente.

## Stack

- Java 21 + Spring Boot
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
