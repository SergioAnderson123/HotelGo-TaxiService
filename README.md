# HotelGo Taxi Service

Panel web y API REST para gestionar a los taxistas del servicio de traslado **hotel → aeropuerto** de HotelGo: autorregistro, aprobación, seguimiento de servicios, calificaciones y notificaciones. La app móvil ([HotelGo](https://github.com/Bearserker10029/HotelGo)) consume esta API; **nunca** accede a la base de datos directamente.

![Java 17](https://img.shields.io/badge/Java-17-orange) ![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4-6DB33F) ![MySQL 8](https://img.shields.io/badge/MySQL-8-4479A1) ![License MIT](https://img.shields.io/badge/license-MIT-blue)

## Qué incluye

| Parte | Descripción |
|---|---|
| Panel web (Thymeleaf) | Landing, autorregistro de conductor, login, panel del superadmin (aprobaciones, conductores, servicios de taxi, configuración) y perfil del taxista |
| API REST `/api/**` | Pedir, seguir y cancelar taxi, aceptar viajes, estados, ubicación, calificaciones, push y fotos. Contrato en [`docs/API.md`](docs/API.md) |
| Seguridad | JWT + sesión web, Firebase Auth para la app, límite de peticiones por IP |
| `infra/lambda/` | Funciones AWS Lambda (fotos a S3, push FCM, sembrado de Firestore) |
| `infra/deploy/` | Scripts de despliegue a EC2 |

## Requisitos

- **JDK 17**
- **MySQL 8** (local o con Docker)
- Git. Maven no hace falta: el proyecto trae `mvnw`.
- Node 20+ solo si vas a modificar los componentes React de `frontend/`.

## Levantarlo en local (5 pasos)

1. **Clona el repositorio**
   ```bash
   git clone https://github.com/SergioAnderson123/HotelGo-TaxiService.git
   cd HotelGo-TaxiService
   ```

2. **Enciende MySQL.** Con Docker:
   ```bash
   docker run -d --name hotelgo-mysql -p 3306:3306 -e MYSQL_ROOT_PASSWORD=root -e MYSQL_DATABASE=hotelgo_taxi mysql:8.0
   ```
   Sin Docker, crea la base en tu MySQL: `CREATE DATABASE IF NOT EXISTS hotelgo_taxi;`

3. **Configura las variables (opcional).** Copia `.env.example` a `.env` y completa lo que necesites. Todo tiene un valor por defecto para desarrollo (`root`/`root` en `localhost:3306`), así que puedes saltarte este paso.

4. **(Opcional) Carga datos de prueba** (taxistas, hoteles, un superadmin):
   ```bash
   mysql -uroot -proot --default-character-set=utf8mb4 hotelgo_taxi < db/seed.sql
   ```

5. **Arranca la aplicación**
   ```bash
   ./mvnw spring-boot:run        # Windows PowerShell: .\mvnw.cmd spring-boot:run
   ```
   Abre <http://localhost:8080>. Las tablas las crea Spring al iniciar.

### Primer ingreso

- Entra a `/login-admin`. Sin `ADMIN_PASSWORD` definida, la app crea `superadmin@hotelgo.com` con una **clave aleatoria que se imprime en la consola** la primera vez.
- Si cargaste `db/seed.sql`, los usuarios de desarrollo están en [`docs/GUIA_DESPLIEGUE_Y_ESTADO.md`](docs/GUIA_DESPLIEGUE_Y_ESTADO.md#22-arrancar-la-web).

| Ruta | Quién |
|---|---|
| `/landing`, `/registro-taxista`, `/login-admin` | Público |
| `/dashboard`, `/aprobaciones`, `/conductores`, `/consulta-conductor`, `/viajes`, `/configuracion`, `/perfil` | Superadmin |
| `/perfil-taxista`, `/cambiar-password` | Taxista |

## Variables de entorno principales

La lista completa y comentada está en [`.env.example`](.env.example).

| Variable | Para qué | Si falta |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | Conexión MySQL | `localhost:3306/hotelgo_taxi`, `root`/`root` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Superadmin inicial | Clave aleatoria en el log |
| `JWT_SECRET` (≥ 32 caracteres) | Firma de tokens | Se genera por arranque |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Correo de aprobación (Gmail SMTP) | No se envían correos |
| `FIREBASE_*` | Login de taxistas con la app móvil | Funciona en modo local sin token de Firebase |
| `PUSH_RELAY_URL`, `FOTOS_RELAY_URL` | Push (FCM) y fotos en S3 | Push solo en el log; fotos en base64 |

> Nunca subas `.env` ni llaves (`*.pem`, JSON de Firebase). Están en `.gitignore`.

## Pruebas

```bash
./mvnw test
```

La prueba `HotelGoTaxiServiceApplicationTests.contextLoads` necesita MySQL encendido en `localhost:3306`. Plan de pruebas manual de punta a punta: [`docs/PLAN_DE_PRUEBAS.md`](docs/PLAN_DE_PRUEBAS.md).

## Con Docker

```bash
./mvnw -DskipTests package   # opcional, el Dockerfile ya compila
docker build -t hotelgo-taxi .
docker run --rm -p 8080:8080 -e DB_HOST=host.docker.internal hotelgo-taxi
```

## Estructura del repositorio

```
.
├── src/main/java/com/hotelgo/taxiservice/
│   ├── auth/          # Login, JWT, seguridad web, límites de peticiones
│   ├── taxista/       # Registro, aprobación, estados, calificaciones
│   ├── viaje/         # Servicios de taxi (solicitar, asignar, seguir, finalizar)
│   ├── configuracion/ # Parámetros del portal
│   ├── email/         # Correos (aprobación, contraseña temporal)
│   ├── hotel/         # Datos de hoteles asociados
│   ├── fotos/ push/   # Integraciones con S3 y FCM
│   ├── tareas/        # Tareas programadas (expiración de servicios)
│   ├── web/           # Controladores de páginas
│   └── common/        # Manejo de errores y utilidades
├── src/main/resources/
│   ├── templates/     # Páginas Thymeleaf
│   └── static/        # CSS, JS y bundle React (rb/)
├── frontend/          # Fuentes React (Vite) del bundle static/rb
├── db/                # schema.sql y seed.sql de referencia
├── docs/              # API, arquitectura, guía de despliegue, plan de pruebas
├── infra/
│   ├── lambda/        # notificar-fcm, procesar-foto, sembrar-firestore
│   └── deploy/        # Scripts de despliegue a EC2
├── Dockerfile
├── .env.example
└── LICENSE
```

Para regenerar el bundle React: `cd frontend && npm install && npm run build`.

## Despliegue en AWS

La arquitectura real (API Gateway → EC2 con Caddy → RDS MySQL, Lambdas, S3, SQS) y los pasos de despliegue están en [`docs/GUIA_DESPLIEGUE_Y_ESTADO.md`](docs/GUIA_DESPLIEGUE_Y_ESTADO.md). Resumen:

```bash
./mvnw -DskipTests package
KEY=<llave.pem> ./infra/deploy/deploy-ec2.sh
```

## Documentación

- [`docs/API.md`](docs/API.md): contrato de la API para la app móvil
- [`docs/GUIA_DESPLIEGUE_Y_ESTADO.md`](docs/GUIA_DESPLIEGUE_Y_ESTADO.md): levantar, desplegar y estado actual
- [`docs/FLUJO_TAXISTAS_Y_API_MOVIL.md`](docs/FLUJO_TAXISTAS_Y_API_MOVIL.md): flujo de taxistas y uso de la API desde la app
- [`docs/ARQUITECTURA_INTEGRACION.md`](docs/ARQUITECTURA_INTEGRACION.md): integración entre la app y este sistema
- [`docs/PLAN_DE_PRUEBAS.md`](docs/PLAN_DE_PRUEBAS.md): plan de pruebas

## Licencia

[MIT](LICENSE) © 2026 equipo HotelGo. Los componentes de `frontend/src/rb` conservan su licencia original ([`REACT-BITS-LICENSE.md`](frontend/src/rb/REACT-BITS-LICENSE.md)).
