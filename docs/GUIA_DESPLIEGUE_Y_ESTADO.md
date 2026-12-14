# HotelGo — Guía de despliegue y estado del sistema

Cómo levantar la **web de gestión de taxistas** (backend + panel web + API) en tu PC y en la nube, cómo conectarla con la
**app Android HotelGo**, y qué está funcionando y qué no. Estado verificado el **17-nov-2026**.

> **Regla de oro:** ningún secreto (contraseñas, claves, tokens) va en el repositorio ni en el chat. Se guardan en
> `/etc/hotelgo.env` de la EC2, en las variables de entorno de las Lambdas y en tu gestor de contraseñas.

## Índice

- [0. Qué es y cómo encajan las piezas](#0-qué-es-y-cómo-encajan-las-piezas)
- **Parte A — Pasos**
  - [1. Lo que necesitas instalar y tener](#1-lo-que-necesitas-instalar-y-tener)
  - [2. Levantarlo en tu PC (sin nube)](#2-levantarlo-en-tu-pc-sin-nube)
  - [3. Levantarlo en la nube (desde cero)](#3-levantarlo-en-la-nube-desde-cero)
  - [4. Conectar la app Android](#4-conectar-la-app-android)
  - [5. Operación del día a día](#5-operación-del-día-a-día)
  - [6. Problemas frecuentes](#6-problemas-frecuentes)
- **Parte B — Estado**
  - [7. Qué funciona (verificado) y qué no](#7-qué-funciona-verificado-y-qué-no)
  - [8. Pendientes y riesgos](#8-pendientes-y-riesgos)
- [9. Enlaces útiles](#9-enlaces-útiles)

---

## 0. Qué es y cómo encajan las piezas

```
                         ┌────────────────────────── Firebase (hotelgo-89e15) ──────────────────────────┐
                         │  Authentication (correo/Google) · Firestore (datos de la app) · FCM (push)    │
                         └───────────────▲──────────────────────────────▲───────────────────▲───────────┘
                                         │ ID token                      │ Firestore          │ FCM HTTP v1
 ┌────────────────┐  HTTPS   ┌───────────┴───────────┐   HTTP :8080  ┌───┴──────────────┐   │
 │ App Android    ├─────────►│  API Gateway (HTTPS)  ├──────────────►│ EC2 · Spring Boot├───┼──► Lambda notificar-fcm
 │ HotelGo        │          │  hotelgo-taxi-api     │               │ (API + panel web)│   │      (push a celulares)
 └────────────────┘          └───────────▲───────────┘               └───┬──────────┬───┘   │
 ┌────────────────┐  HTTPS               │                               │ JDBC     │ HTTPS │
 │ Navegador      ├──────────────────────┘                    ┌──────────▼───┐   ┌──▼───────▼────┐
 │ (panel web)    │  ── sube fotos directo a S3 ───────────►  │ RDS MySQL    │   │ Lambda        │
 └────────────────┘                                           │ hotelgo_taxi │   │ procesar-foto │──► S3 hotelgo-fotos-…
                                                              └──────────────┘   └───────────────┘
```

| Pieza | Qué hace | Dónde vive |
|---|---|---|
| **Web de gestión de taxistas** (este repo, Spring Boot 4 + Thymeleaf) | Panel del **superadmin** (aprobar taxistas, ver viajes, hoteles, configuración), portal del **taxista** (perfil), registro de taxistas y la **API REST** | EC2 `hotelgo-iot` |
| **API REST** (`/api/**`, contrato en [`API.md`](API.md)) | Lo que usa la app: pedir/seguir/cancelar taxi, aceptar viajes, estados, ubicación, calificaciones, dispositivos push, fotos | La misma aplicación |
| **App Android HotelGo** (repo [`Bearserker10029/HotelGo`](https://github.com/Bearserker10029/HotelGo)) | Cuatro roles: huésped, taxista, admin de hotel y superadmin. Nunca toca la base de la web: solo habla con la API | Celulares / emulador |
| **MySQL (RDS)** | Taxistas, usuarios, viajes, hoteles, calificaciones, dispositivos, sesiones web | RDS `database-iot` |
| **API Gateway** | Da **HTTPS** y una URL estable delante de la EC2 | `hotelgo-taxi-api` |
| **Lambda `notificar-fcm`** | Recibe de Spring "avisa a estos celulares" y llama a Firebase Cloud Messaging (push) | AWS Lambda |
| **Lambda `procesar-foto` + S3** | Firma subidas de fotos, valida/reduce las imágenes y las publica | AWS Lambda + bucket |
| **Firebase** | Inicio de sesión (la web y la app comparten usuarios), Firestore de la app y push | Proyecto `hotelgo-89e15` |

**URLs actuales** (Learner Lab, región `us-east-1`):

| Qué | URL |
|---|---|
| Panel web / API (HTTPS) | `https://amqhepkll7.execute-api.us-east-1.amazonaws.com` |
| EC2 (solo para administrar) | `35.173.39.26` (IP elástica), puerto `8080` y `22` |
| Lambda push | `https://vuzzucsjhrvuewamoz7qtvs54m0zgtkv.lambda-url.us-east-1.on.aws/` |
| Lambda fotos | `https://y63s36osjtkdq2eondkxpq54aq0orjwu.lambda-url.us-east-1.on.aws/` |
| Bucket de fotos | `hotelgo-fotos-058264519009` |

---

# Parte A — Pasos

## 1. Lo que necesitas instalar y tener

**Cuentas y accesos**

| Qué | Para qué | Enlace |
|---|---|---|
| **AWS Academy Learner Lab** (cuenta `voclabs`) | EC2, RDS, API Gateway, Lambda, S3 | [awsacademy.com](https://www.awsacademy.com/) → tu curso → *Learner Lab* → **Start Lab** → botón **AWS** |
| **Firebase** proyecto `hotelgo-89e15` (rol Editor/Propietario) | Autenticación, Firestore, push | [console.firebase.google.com](https://console.firebase.google.com/project/hotelgo-89e15/overview) |
| **Google Cloud** mismo proyecto (para la federación del push) | Workload Identity Federation | [console.cloud.google.com](https://console.cloud.google.com/home/dashboard?project=hotelgo-89e15) |
| **GitHub** | Código | [Web](https://github.com/SergioAnderson123/HotelGo-TaxiService) · [App](https://github.com/Bearserker10029/HotelGo) |
| La llave SSH `iotpasswd.pem` | Entrar a la EC2 y desplegar | Te la pasa el equipo (no está en el repo) |

**Programas en tu PC (Windows)**

| Programa | Versión | Para qué | Descarga |
|---|---|---|---|
| Git (incluye **Git Bash**) | cualquiera | clonar y correr los `.sh` | [git-scm.com](https://git-scm.com/downloads) |
| **JDK 17** | 17 | compilar y correr la web | [adoptium.net](https://adoptium.net/temurin/releases/?version=17) |
| **MySQL 8** | 8.0 | base de datos local | [dev.mysql.com](https://dev.mysql.com/downloads/installer/) |
| **Android Studio** | reciente (trae su JDK) | compilar la app y el emulador | [developer.android.com/studio](https://developer.android.com/studio) |
| **Python 3.12+** + `pip` | 3.12 | empaquetar y probar las Lambdas | [python.org](https://www.python.org/downloads/) |
| Node.js 20+ | opcional | solo si modificas `frontend/` (componentes React Bits) | [nodejs.org](https://nodejs.org/) |
| `curl`, `ssh`, `scp`, `openssl` | — | vienen con Git Bash | — |

**Clonar los dos repos**

```bash
git clone https://github.com/SergioAnderson123/HotelGo-TaxiService.git
git clone https://github.com/Bearserker10029/HotelGo.git       # rama firebase_auth
cd HotelGo && git checkout firebase_auth
```

---

## 2. Levantarlo en tu PC (sin nube)

Sirve para desarrollar y probar sin gastar créditos del laboratorio.

### 2.1 Base de datos

Con MySQL 8 corriendo en `localhost:3306`, crea la base (usuario `root` / clave `root`, o ajusta `DB_USER`/`DB_PASSWORD`):

```powershell
cd HotelGo-TaxiService
mysql -uroot -proot -e "CREATE DATABASE IF NOT EXISTS hotelgo_taxi"
```

Si PowerShell no encuentra `mysql`, está en `C:\Program Files\MySQL\MySQL Server 8.0\bin`.
Las tablas las crea Spring solas al arrancar (`ddl-auto=update`). Datos de prueba opcionales (taxistas, usuarios, hoteles):

```powershell
mysql -uroot -proot --default-character-set=utf8mb4 -e "source db/schema.sql"
mysql -uroot -proot --default-character-set=utf8mb4 -e "source db/seed.sql"
```

### 2.2 Arrancar la web

```powershell
$env:JAVA_HOME = "C:\ruta\a\jdk-17"           # si Java 17 no es el predeterminado
./mvnw spring-boot:run                         # → http://localhost:8080
```

Variables opcionales (todas tienen valor por defecto para desarrollo; la lista completa está en [`.env.example`](../.env.example)):

| Variable | Para qué | Si no la pones |
|---|---|---|
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Superadmin inicial (se crea solo si no hay ninguno) | Se crea `superadmin@hotelgo.com` con una **clave aleatoria que se imprime en la consola** |
| `JWT_SECRET` (≥ 32 caracteres) | Firma de los tokens | Se genera uno por arranque (los tokens caducan al reiniciar) |
| `FIREBASE_API_KEY`, `FIREBASE_AUTH_DOMAIN`, `FIREBASE_PROJECT_ID`, `FIREBASE_APP_ID`… | Registro de taxistas con Firebase en el formulario web | El registro funciona **sin** crear cuenta en Firebase (modo local) |
| `PUSH_RELAY_URL/SECRET`, `FOTOS_RELAY_URL/SECRET/BASE_URL` | Push y fotos en S3 | Push: solo se anota en el log. Fotos: se guardan en base64 |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Correo de aprobación al taxista (Gmail SMTP con *contraseña de aplicación*) | El correo no se envía (queda un aviso en el log) |

**Usuarios de prueba** (solo si cargaste `db/seed.sql`; son claves de **desarrollo**, en la nube no existen):

| Rol | Correo | Clave |
|---|---|---|
| Superadmin | `superadmin@hotelgo.com` | `Admin123!` |
| Taxista habilitado | `carlos.quispe@gmail.com`, `rosa.huaman@gmail.com` | `Taxista123!` |
| Taxista pendiente | `miguel.torres@gmail.com` | `Taxista123!` |

Páginas: <http://localhost:8080/> (landing) · `/login-admin` · `/registro-taxista` · `/dashboard` (superadmin) · `/perfil-taxista` (taxista).

### 2.3 Pruebas automáticas del backend

```powershell
./mvnw test        # 204 pruebas
```

> La prueba `HotelGoTaxiServiceApplicationTests.contextLoads` **necesita MySQL encendido en `localhost:3306`** (paso 2.1).
> Sin base de datos esa única prueba falla; las demás no dependen de ella.

### 2.4 App Android contra tu PC (emulador)

```powershell
cd ..\HotelGo
./gradlew :app:installDebug -PtaxiApiUrl=http://10.0.2.2:8080/        # 10.0.2.2 = tu PC visto desde el emulador
adb shell pm grant com.example.hotelgo android.permission.ACCESS_LOCAL_NETWORK   # solo Android 17 (API 37)
```

Sin `-PtaxiApiUrl` la app apunta a la nube (`https://amqhepkll7.execute-api…`). Detalles de uso del emulador y de cómo
actuar como taxista sin la app de taxista están en [`docs/ARQUITECTURA_INTEGRACION.md`](ARQUITECTURA_INTEGRACION.md) §0.2.

### 2.5 (Opcional) Componentes visuales del panel

Los efectos del panel (React Bits) ya vienen compilados en `src/main/resources/static/rb`. Solo si los modificas:
`cd frontend && npm install && npm run build`.

---

## 3. Levantarlo en la nube (desde cero)

Orden recomendado. Cada paso indica **cómo comprobar que quedó bien**. Región siempre **`us-east-1` (N. Virginia)**.

### 3.1 Iniciar el Learner Lab

1. [AWS Academy](https://www.awsacademy.com/) → tu curso → **Learner Lab** → **Start Lab** (espera el punto **verde**) → **AWS**.
2. Las sesiones duran unas horas y **al terminar se apagan las instancias** (ver §5). Los recursos (RDS, bucket, Lambdas, API Gateway) se conservan.
3. En el laboratorio no se pueden crear roles IAM: **todo usa el rol existente `LabRole`**.

### 3.2 Base de datos (RDS MySQL)

1. [RDS → Crear base de datos](https://us-east-1.console.aws.amazon.com/rds/home?region=us-east-1#launch-dbinstance:) · **MySQL 8.0** · plantilla *Free tier* / *Dev* · identificador `database-iot` (o el que quieras).
2. Usuario maestro `admin` + **una contraseña nueva y fuerte** (guárdala; solo letras, números y `. _ ~ @ % ^ * + = -` para que funcione con el script de rotación).
3. Clase `db.t3.micro`, 20 GB, **VPC por defecto**. No necesitas crear la base `hotelgo_taxi`: la app la crea (`createDatabaseIfNotExist=true`).
4. Grupo de seguridad (se crea como `rds-…`): regla de entrada **MySQL/Aurora 3306 con origen = el grupo de seguridad de la EC2** (no `0.0.0.0/0`; ver §8).
5. Anota el **endpoint** (`database-iot.xxxxxxxx.us-east-1.rds.amazonaws.com`).

✔ Comprobación: estado **Disponible** en [RDS → Bases de datos](https://us-east-1.console.aws.amazon.com/rds/home?region=us-east-1#databases:).

### 3.3 Servidor (EC2)

1. [EC2 → Lanzar instancia](https://us-east-1.console.aws.amazon.com/ec2/home?region=us-east-1#LaunchInstances:) · **Amazon Linux 2023** · `t3.micro` · nombre `hotelgo-iot`.
2. **Par de claves**: crea `iotpasswd` (`.pem`) y guárdalo (`chmod 600` en Git Bash).
3. Grupo de seguridad (`launch-wizard-1`): entrada **TCP 8080** (`0.0.0.0/0`: el API Gateway no tiene IP fija; ver §8) y **SSH 22 solo desde tu IP** ("Mi IP").
4. [Asignar una **IP elástica**](https://us-east-1.console.aws.amazon.com/ec2/home?region=us-east-1#Addresses:) y asociarla a la instancia (así la IP no cambia al apagar/encender).
5. Java 17 y el servicio los instala el script de despliegue (§3.6).

✔ Comprobación: `ssh -i ~/.ssh/iotpasswd.pem ec2-user@<IP_ELASTICA>` entra.

### 3.4 Firebase (una sola vez)

1. [Authentication → Método de acceso](https://console.firebase.google.com/project/hotelgo-89e15/authentication/providers): activar **Correo/contraseña** y **Google**.
2. [Configuración del proyecto → General → Tus apps](https://console.firebase.google.com/project/hotelgo-89e15/settings/general): app **Web** "HotelGo Taxi Web". Copia su configuración (`apiKey`, `authDomain`, `appId`, `messagingSenderId`, `storageBucket`) → van a `/etc/hotelgo.env` como `FIREBASE_*`.
3. App **Android** `com.example.hotelgo`: descarga `google-services.json` (ya está en `HotelGo/app/`). Agrega las **huellas SHA-1/SHA-256** de cada PC de desarrollo (para Google Sign-In): `./gradlew signingReport`.
4. [Firestore](https://console.firebase.google.com/project/hotelgo-89e15/firestore): base creada y **reglas** que permitan lo que usa la app (colecciones `cuentas`, `reservas`, etc.). Las reglas viven en la consola de Firebase, no en el repo.
5. Dominios autorizados: en [Authentication → Configuración](https://console.firebase.google.com/project/hotelgo-89e15/authentication/settings) agrega el dominio del API Gateway (`amqhepkll7.execute-api.us-east-1.amazonaws.com`).

### 3.5 Variables de entorno del servidor (`/etc/hotelgo.env`)

Las crea el script la primera vez (te pide la clave del RDS). Después se editan con `sudo nano /etc/hotelgo.env` y `sudo systemctl restart hotelgo-taxi`. Permisos `600`.

| Variable | Valor / cómo obtenerlo |
|---|---|
| `SERVER_PORT` | `8080` |
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://<endpoint RDS>:3306/hotelgo_taxi?createDatabaseIfNotExist=true&useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true` |
| `DB_USER` / `DB_PASSWORD` | usuario y clave del RDS |
| `JWT_SECRET` | `openssl rand -hex 32` (el script lo genera) |
| `JWT_PROTECT_ALL_API` | `true` |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | superadmin inicial (solo se usa si no existe ninguno) |
| `PUBLIC_URL` | `https://<id>.execute-api.us-east-1.amazonaws.com` (paso 3.7) |
| `APP_URL` | igual que `PUBLIC_URL` |
| `SERVER_SERVLET_SESSION_COOKIE_SECURE` | `true` (solo HTTPS) |
| `SERVER_TOMCAT_USE_RELATIVE_REDIRECTS` | `true` |
| `FIREBASE_API_KEY`, `FIREBASE_AUTH_DOMAIN`, `FIREBASE_PROJECT_ID`, `FIREBASE_STORAGE_BUCKET`, `FIREBASE_MESSAGING_SENDER_ID`, `FIREBASE_APP_ID` | del paso 3.4 |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | Gmail + **contraseña de aplicación** ([crear aquí](https://myaccount.google.com/apppasswords)). **Hoy no están definidas en la nube** → los correos de aprobación no se envían |
| `PUSH_RELAY_URL`, `PUSH_RELAY_SECRET` | URL de la Lambda `notificar-fcm` y su secreto (§3.8) |
| `FOTOS_RELAY_URL`, `FOTOS_RELAY_SECRET`, `FOTOS_BASE_URL` | Lambda `procesar-foto`, su secreto y `https://hotelgo-fotos-<cuenta>.s3.us-east-1.amazonaws.com` (§3.9) |
| `ORIGIN_VERIFY_SECRET` | **Opcional y pendiente** (§8) |
| `RATELIMIT_*`, `VIAJE_EXPIRA_MINUTOS`, `DISPOSITIVO_EXPIRA_DIAS` | opcionales (ver `.env.example`) |

### 3.6 Compilar y desplegar

Desde Git Bash, en la carpeta `HotelGo-TaxiService`:

```bash
export JAVA_HOME="/c/ruta/a/jdk-17"
./mvnw -DskipTests package                                   # genera target/taxi-service-0.0.1-SNAPSHOT.jar
KEY=~/.ssh/iotpasswd.pem EC2_HOST=<IP_ELASTICA> RDS_HOST=<endpoint RDS> ./infra/deploy/deploy-ec2.sh
```

El script: sube el `.jar`, instala Java 17 si falta, crea el servicio **`hotelgo-taxi`** (systemd, arranca solo al encender la máquina), crea `/etc/hotelgo.env` **solo si no existe** (te pide la clave del RDS) y reinicia. Si ya existía el archivo lo conserva.
La **primera** vez imprime la clave del superadmin generada: anótala y cámbiala (§5).

✔ Comprobación (desde tu PC): `curl -i http://<IP_ELASTICA>:8080/login-admin` → `200`.
Logs: `ssh … 'sudo journalctl -u hotelgo-taxi -f'`.

### 3.7 HTTPS con API Gateway

1. [API Gateway → Crear API](https://us-east-1.console.aws.amazon.com/apigateway/main/precreate?region=us-east-1) → **HTTP API** → nombre `hotelgo-taxi-api`.
2. **Integración:** tipo *HTTP*, método `ANY`, URL `http://<IP_ELASTICA>:8080/{proxy}`.
3. **Ruta:** `ANY /{proxy+}` → esa integración. **Etapa:** `$default` con despliegue automático.
4. Copia la **URL de invocación** y ponla en `PUBLIC_URL` y `APP_URL` de `/etc/hotelgo.env` (§3.5); reinicia el servicio.
5. Agrégala como dominio autorizado en Firebase (§3.4 punto 5).

✔ Comprobación: abrir la URL en el navegador muestra la landing con candado; `curl -i <URL>/api/viajes` → `401`.
Datos útiles: el gateway **no** envía `X-Forwarded-For`, envía `Forwarded: for=<IP real>` (el límite de uso ya lo contempla).

### 3.8 Notificaciones push (Lambda `notificar-fcm`)

Guía paso a paso en [`infra/lambda/notificar-fcm/README.md`](../infra/lambda/notificar-fcm/README.md). Resumen:

1. Empaquetar: `cd infra/lambda/notificar-fcm && python build.py` → `dist/notificar-fcm.zip`.
2. [Lambda → Crear función](https://us-east-1.console.aws.amazon.com/lambda/home?region=us-east-1#/create/function): `notificar-fcm`, **Python 3.12**, rol **`LabRole`**, 256 MB, 30 s, **URL de función** con autenticación `NONE`. Subir el zip.
3. **Variables de la Lambda:** `PUSH_SECRET` (un secreto largo) y `FCM_SERVICE_ACCOUNT` = el JSON de configuración de la federación (paso 4).
4. **Autenticación con Google sin clave** (la organización de Google **prohíbe crear claves** de cuenta de servicio): en [Cloud Shell](https://shell.cloud.google.com/?project=hotelgo-89e15) ejecuta el bloque del README ("ruta sin clave"); crea el *workload identity pool* `aws-lambda` y entrega un `cred.json` (no es secreto) que se pega en `FCM_SERVICE_ACCOUNT`. Antes: `gcloud services enable iamcredentials.googleapis.com sts.googleapis.com --project=hotelgo-89e15`.
5. En la EC2: `PUSH_RELAY_URL=<URL de la Lambda>` y `PUSH_RELAY_SECRET=<el mismo PUSH_SECRET>`; reiniciar.

✔ Comprobación: `curl -X POST <URL Lambda>` sin cabecera → `401`; con `X-Push-Secret` y un token inválido → `200 {"invalidTokens":[…]}` (prueba que la Lambda llegó hasta Google).

### 3.9 Fotos de taxistas (S3 + Lambda `procesar-foto`)

Guía en [`infra/lambda/procesar-foto/README.md`](../infra/lambda/procesar-foto/README.md). Resumen:

1. [S3 → Crear bucket](https://us-east-1.console.aws.amazon.com/s3/bucket/create?region=us-east-1) `hotelgo-fotos-<id de cuenta>` (privado por defecto).
2. Lambda `procesar-foto` (Python 3.12, `LabRole`, **512 MB**, 30 s, URL de función `NONE`) con el zip de `python build.py`; variables `FOTOS_BUCKET`, `FOTOS_REGION=us-east-1`, `FOTOS_SECRET`.
3. **Desencadenador S3**: bucket de fotos, *todos los eventos de creación*, **prefijo `raw/`**.
4. **Lectura pública solo de `pub/`** (paso de seguridad, lo hace una persona): *Permisos → Bloquear acceso público → editar →* desmarcar las dos opciones de "políticas de bucket"; pegar la política y el CORS del README de la Lambda.
5. En la EC2: `FOTOS_RELAY_URL`, `FOTOS_RELAY_SECRET` (= `FOTOS_SECRET`) y `FOTOS_BASE_URL`.
6. Una vez, como superadmin: `POST /api/fotos/migrar` (mueve a S3 las fotos que estaban en base64) y luego `FOTOS_PERMITIR_BASE64=false`.

### 3.10 Cuenta del superadmin

- Primera vez: se crea sola con `ADMIN_EMAIL`/`ADMIN_PASSWORD` (si no defines la clave, queda en el log: `journalctl -u hotelgo-taxi | grep "Contrasena temporal"`).
- **Cambiar la clave después** (la web no tiene pantalla para esto): genera un hash BCrypt y actualízalo en la base, entrando a la EC2.
  ```bash
  pip install bcrypt && python -c "import bcrypt;print(bcrypt.hashpw(b'NuevaClave123!',bcrypt.gensalt(10)).decode())"
  # luego, con un cliente MySQL conectado al RDS desde la EC2:
  # UPDATE usuarios SET password_hash='<hash>' WHERE correo='superadmin@hotelgo.com';
  ```
- Los taxistas **no** se crean a mano: se registran en `/registro-taxista` y el superadmin los aprueba en `/aprobaciones`.

### 3.11 Comprobación final de la nube (5 minutos)

```bash
G=https://<id>.execute-api.us-east-1.amazonaws.com
curl -s -o /dev/null -w "landing %{http_code}\n"       $G/                  # 200
curl -s -o /dev/null -w "login %{http_code}\n"         $G/login-admin       # 200
curl -s -o /dev/null -w "api sin sesion %{http_code}\n" $G/api/viajes       # 401
curl -s -o /dev/null -w "push lambda %{http_code}\n"   -X POST <URL Lambda push> -d '{}'   # 401
curl -s -o /dev/null -w "fotos lambda %{http_code}\n"  -X POST <URL Lambda fotos> -d '{}'  # 401
```
Y recorre el [`PLAN_DE_PRUEBAS.md`](PLAN_DE_PRUEBAS.md).

---

## 4. Conectar la app Android

| Qué | Cómo |
|---|---|
| Compilar contra la **nube** | `./gradlew :app:installDebug` (usa la URL del API Gateway por defecto) |
| Compilar contra tu **PC** | `./gradlew :app:installDebug -PtaxiApiUrl=http://10.0.2.2:8080/` + `adb shell pm grant com.example.hotelgo android.permission.ACCESS_LOCAL_NETWORK` (Android 17) |
| Cambiar la URL de la nube | `app/build.gradle` → valor por defecto de `taxiApiUrl` |
| Emulador recomendado | Pixel 4 con imagen **Google APIs/Play** (necesita Play Services para Firebase y push) |
| APK | `app/build/outputs/apk/debug/app-debug.apk` |
| Notificaciones | Android 13+ pide permiso `POST_NOTIFICATIONS` la primera vez: aceptar |

**Cómo se entiende la app con la web:** el huésped inicia sesión con Firebase; la app manda el **ID token** en `Authorization: Bearer …` a la API; el servidor lo valida contra Google y resuelve el rol. El taxista usa la misma cuenta que registró en la web (`POST /api/auth/firebase` devuelve si está `HABILITADO`).

---

## 5. Operación del día a día

**Al empezar a trabajar (el laboratorio se apagó):**

1. AWS Academy → **Start Lab** → esperar el punto verde.
2. La EC2 vuelve a **En ejecución** sola (o inícialas en [EC2 → Instancias](https://us-east-1.console.aws.amazon.com/ec2/home?region=us-east-1#Instances:)). La **IP elástica se mantiene**, así que el API Gateway sigue apuntando bien.
3. El servicio `hotelgo-taxi` arranca solo (está *enabled*). Tarda **~2–3 minutos** desde que la instancia dice "En ejecución". Mientras tanto el gateway responde **503**.
4. Comprobar con §3.11. Si el RDS estaba detenido: [RDS → Acciones → Iniciar](https://us-east-1.console.aws.amazon.com/rds/home?region=us-east-1#databases:).

**Comandos útiles** (Git Bash):

```bash
ssh -i ~/.ssh/iotpasswd.pem ec2-user@<IP>                       # entrar
sudo systemctl status hotelgo-taxi                               # estado
sudo journalctl -u hotelgo-taxi -f                               # logs en vivo
sudo systemctl restart hotelgo-taxi                              # reiniciar (30 s)
sudo nano /etc/hotelgo.env && sudo systemctl restart hotelgo-taxi # cambiar variables
```

**Desplegar una nueva versión:** `./mvnw -DskipTests package` → `KEY=… ./infra/deploy/deploy-ec2.sh` (conserva `/etc/hotelgo.env`).
**Despliegue liviano (con internet lento):** tras el mismo `package`, `KEY=… ./infra/deploy/deploy-rapido.sh` sube solo tus clases (~1,5 MB en vez de 63 MB) y reutiliza las librerías del `.jar` ya instalado. Requiere haber hecho antes un despliegue completo; si cambias el `pom.xml` el script lo detecta y pide el completo. La versión anterior queda en `/opt/hotelgo/app.anterior`.
**Rotar contraseñas (RDS/Gmail):** cámbiala en AWS/Google y enseguida `KEY=… ./infra/deploy/rotar-credenciales.sh`.

---

## 6. Problemas frecuentes

| Síntoma | Causa probable | Qué hacer |
|---|---|---|
| El API Gateway responde **503** | La EC2 está apagada o arrancando (laboratorio reiniciado) | §5; esperar 2–3 min |
| `ssh` da *timeout* | EC2 apagada, o tu IP cambió y el puerto 22 está restringido a "Mi IP" | Encender la EC2 / actualizar la regla del puerto 22 |
| `429 Too Many Requests` | Más de 10 inicios de sesión/registros o 300 peticiones por minuto desde la misma IP | Esperar el tiempo de `Retry-After` |
| `403 Acceso directo no permitido` | Activaste `ORIGIN_VERIFY_SECRET` y llamas a la IP de la EC2 sin pasar por el gateway | Llamar por la URL del gateway, o vaciar la variable |
| La app no conecta a `10.0.2.2` (Android 17) | Falta el permiso de red local | `adb shell pm grant … ACCESS_LOCAL_NETWORK` |
| Lambda `notificar-fcm` → `502 … IAM Service Account Credentials API` | API de Google desactivada | `gcloud services enable iamcredentials.googleapis.com sts.googleapis.com --project=hotelgo-89e15` |
| Lambda `procesar-foto` responde 401 desde Spring | `FOTOS_SECRET` (Lambda) ≠ `FOTOS_RELAY_SECRET` (EC2) | Igualar ambos |
| Subes una foto y no se ve (403) | Falta abrir la lectura pública de `pub/*` en el bucket | §3.9 punto 4 |
| El registro web guarda la foto en base64 | `FOTOS_RELAY_URL` vacío o la Lambda no responde (se usa el respaldo) | Revisar §3.9 |
| No llegan correos de aprobación | `MAIL_USERNAME/PASSWORD` no definidos en la nube | §3.5 |
| `contextLoads` falla al correr `mvnw test` | No hay MySQL local | Arrancar el servicio de MySQL (`MySQL80`) |
| Falla Google Sign-In en un emulador/PC nuevo | Falta su huella SHA-1 en Firebase | §3.4 punto 3 |
| Varias pruebas fallan tras `git pull` en la app | Los tests de `ClientStatsRepositoryTest` quedaron desfasados con el refactor de repositorios | Ver §8 |

---

# Parte B — Estado

## 7. Qué funciona (verificado) y qué no

Leyenda: ✅ comprobado el 17-nov-2026 · 🟡 comprobado antes (16-nov) o parcialmente · ❌ no funciona / falta · ⏳ no probado todavía.
"Comprobado" = ejecuté la prueba (comandos, emulador o consola), no solo leí el código.

### 7.1 Backend / web de gestión de taxistas

| # | Qué | Estado | Evidencia |
|---|---|---|---|
| 1 | Compila y empaqueta (`mvnw package`) | ✅ | jar de 63 MB generado y desplegado |
| 2 | Pruebas automáticas del backend | ✅ 117/118 | La única que falla (`contextLoads`) necesita MySQL local; ver §2.3 |
| 3 | Panel web en la nube (landing, login, registro, estáticos) | ✅ | `/`, `/login-admin`, `/registro-taxista`, `/css`, `/js` → 200 por HTTPS |
| 4 | Páginas privadas protegidas | ✅ | `/dashboard`, `/aprobaciones`, `/conductores`, `/viajes`, `/configuracion`, `/perfil`, `/perfil-taxista` → 401 sin sesión |
| 5 | Servicio en la EC2 estable | ✅ | `active` y `enabled`; arranca solo; RAM 386/916 MB; disco 2,1/8 GB; 0 errores en los últimos 20 min |
| 6 | Autoregistro de taxista (web → estado PENDIENTE) y aprobación por el superadmin | 🟡 | Cubierto por pruebas unitarias y probado en sesiones anteriores; **no repetido hoy desde el navegador** |
| 7 | Roles: SUPERADMIN, ADMIN_HOTEL (nuevo, de Luis), TAXISTA, CLIENTE | ✅ | Permisos por rol cubiertos por pruebas (`ViajeControllerRolesTest`, `ViajeAdminHotelTest`, `ViajeHuespedTest`, `ViajeTaxistaTest`) |
| 8 | Flujo de viaje: SOLICITADO → ASIGNADO → EN_CAMINO → EN_TRASLADO → FINALIZADO (QR) y CANCELADO | ✅ | Pruebas unitarias + flujo completo en emulador y por API (16-nov) |
| 9 | Aceptar un viaje es atómico (dos taxistas a la vez: gana uno) | ✅ | `asignarSiSigueSolicitado` (UPDATE único) + prueba |
| 10 | Calificaciones (solo a quien hizo tu viaje FINALIZADO, una vez) | ✅ | Pruebas `ViajeHuespedTest` |
| 11 | Servicios sin taxista expiran a los 30 min y avisan al huésped | ✅ | `ExpirarViajesTest` (en la nube se activa solo; no esperé 30 min) |
| 12 | Límite de uso por IP (10/min en sesión y registro, 300/min API) | ✅ | Probado en la nube: el intento 11 devuelve 429, aun con cabeceras falsificadas |
| 13 | Validación de fotos (`fotoUrl`) | ✅ | `FotoUrlPolicyTest` |
| 14 | Base de datos RDS | ✅ | La app responde y crea/lee tablas (RDS disponible) |
| 15 | Correos de aprobación al taxista | ❌ en la nube | `MAIL_USERNAME/PASSWORD` no están definidos en `/etc/hotelgo.env` |
| 16 | `X-Origin-Verify` (solo vía gateway) | ⏳ código listo, **sin activar** | Falta la cabecera en el gateway y `ORIGIN_VERIFY_SECRET` |
| 17 | Inicio de sesión del superadmin en el panel desde el navegador | ⏳ | No tengo su clave actual (se rotó); probar con el plan |

### 7.2 La API que conecta la web con la app

| # | Qué | Estado | Evidencia |
|---|---|---|---|
| 18 | Autenticación con ID token de Firebase (firma, emisor, audiencia, vigencia, correo verificado) | ✅ | `FirebaseTokenServiceTest`, `FirebaseAuthServiceTest`; flujo real en emulador |
| 19 | Rutas `/api/**` exigen sesión/token | ✅ | 401 en `/api/viajes`, `/api/taxistas/disponibles`, `/api/configuracion`, `/api/hoteles`, `/api/fotos/presign`, `/api/dispositivos`, `/api/auth/me` |
| 20 | Huésped: pedir taxi, seguimiento cada 5 s, QR, cancelar, calificar | ✅ | Probado de punta a punta en el emulador Pixel 4 contra el backend (16-nov) |
| 21 | Taxista: login con estado de aprobación, pedidos disponibles, aceptar, estados, ubicación, finalizar con QR, historial | 🟡 | Hecho por Luis (Fase 2); backend cubierto por pruebas; **recorrido completo en la app no repetido hoy** |
| 22 | Admin de hotel: ver y cancelar solo los viajes de su hotel | 🟡 | Hecho por Luis; cubierto por `ViajeAdminHotelTest`; **sin probar en la app** |
| 23 | Registro de dispositivos para push (`POST/DELETE /api/dispositivos`) | ✅ | El emulador registró su token en la nube (HTTP 200) |
| 24 | Push: Lambda → FCM → celular | ✅ | Notificación "Tu taxista va en camino" recibida en el Pixel 4 con la app en segundo plano (16-nov); la Lambda sigue respondiendo (401 sin secreto, hoy) |
| 25 | Push: **Spring → Lambda** disparado por un viaje real | ⏳ | Falta un taxista `HABILITADO` en línea que acepte un viaje (ver plan: P-79 a P-82 y sección J) |
| 26 | Fotos en S3: firma de subida y límites (5 MB, solo imágenes) | ✅ | Subida real aceptada (204); >5 MB y otro tipo rechazados por S3 (16-nov) |
| 27 | Fotos en S3: se procesan y se ven públicamente | ❌ pendiente | Las URLs de `pub/` dan **403** hasta que se abra la lectura pública (§3.9 punto 4) |
| 28 | Migración de fotos base64 → S3 (`POST /api/fotos/migrar`) | ⏳ | Depende de la fila anterior |

### 7.3 Infraestructura en la nube

| # | Qué | Estado | Evidencia |
|---|---|---|---|
| 29 | API Gateway `hotelgo-taxi-api` (ruta `ANY /{proxy+}` → EC2:8080) | ✅ | Todas las páginas responden por HTTPS |
| 30 | EC2 con IP elástica `35.173.39.26` | ✅ | La IP se mantuvo tras reiniciar el laboratorio |
| 31 | Lambda `notificar-fcm` y federación Google ↔ AWS | ✅ | Responde; llegó a FCM (tokens inválidos devueltos) |
| 32 | Lambda `procesar-foto` + bucket + desencadenador `raw/` | ✅ creadas | Responde 401 sin secreto; el procesamiento de punta a punta depende de la lectura pública |
| 33 | Recuperación tras reiniciar el laboratorio | ✅ | Hoy: 503 → ~3 min → todo 200/401 sin intervención |

### 7.4 App Android (rama `firebase_auth`, tras traer los cambios de tus compañeros)

| # | Qué | Estado | Evidencia |
|---|---|---|---|
| 34 | Compila y genera el APK | ✅ | `app-debug.apk` generado desde una copia limpia del código subido a GitHub |
| 35 | Pruebas unitarias de la app | 🟡 36/38 | Fallan 2 en `ClientStatsRepositoryTest` (los repositorios de hoteles/habitaciones ya no devuelven datos de ejemplo tras el refactor de Bearserker10029; el test quedó desfasado) |
| 36 | Pruebas locales sin subir a GitHub | ❌ no compilan | `ReservationRepositoryTest` (tuyo, sin commitear) usa un método que cambió; bloquea `testDebugUnitTest` en tu carpeta |
| 37 | Push en la app (FCM, registro/baja del token, avisos de huésped y taxista) | ✅ | Probado en el emulador (16-nov) |
| 38 | Nuevas pantallas de tus compañeros (búsqueda de hoteles, métodos de pago, direcciones guardadas, preferencias, perfil del taxista…) | ⏳ | Entraron hoy con el `git pull`; **no las he abierto**: recorrer con el plan de pruebas |

## 8. Pendientes y riesgos

| Prioridad | Qué | Detalle |
|---|---|---|
| Alta | **Abrir la lectura pública de `pub/` y el CORS del bucket** | Sin esto las fotos subidas no se ven. Pasos en `infra/lambda/procesar-foto/README.md` |
| Alta | **Cerrar RDS y puerto 22** | Hoy `3306` y `22` aceptan `0.0.0.0/0`. RDS → solo desde el grupo de la EC2; SSH → solo "Mi IP". Avisar antes al dueño del proyecto IoT (comparte el RDS) |
| Alta | **Rotar contraseñas de RDS y Gmail** | Se compartieron por chat; la de Gmail sigue en el historial de git (commit `0b9b1df`). Usar `infra/deploy/rotar-credenciales.sh` |
| Media | Activar `X-Origin-Verify` | Orden: primero el gateway (asignación de parámetros `overwrite:header.X-Origin-Verify`), después `ORIGIN_VERIFY_SECRET` |
| Media | Configurar el correo en la nube | `MAIL_USERNAME`, `MAIL_PASSWORD` (contraseña de aplicación nueva) |
| Media | Probar el push real con un taxista | Ver P-79 a P-82 y la sección J del plan de pruebas |
| Media | Arreglar los tests desfasados de la app | `ClientStatsRepositoryTest` y `ReservationRepositoryTest` |
| Baja | Usar la miniatura `_thumb.jpg` en la app (ahorra datos) | `ImageLoader` ya carga `https://` |
| Baja | Retirar la "doble escritura" a Firestore (colección `viajes`) | Documentado en `ARQUITECTURA_INTEGRACION.md` §0.3 |

**Riesgos conocidos:** (1) el **Learner Lab** apaga la EC2 al terminar la sesión y tiene créditos limitados; (2) los secretos de las Lambdas
(`PUSH_SECRET`, `FOTOS_SECRET`) y `/etc/hotelgo.env` son la única copia — si se pierden hay que generar nuevos en ambos lados;
(3) la EC2 es una sola `t3.micro` sin respaldo; (4) el RDS es compartido con otro proyecto.

---

## 9. Enlaces útiles

| Qué | Enlace |
|---|---|
| Consola AWS | <https://console.aws.amazon.com/> |
| EC2 · Instancias | <https://us-east-1.console.aws.amazon.com/ec2/home?region=us-east-1#Instances:> |
| EC2 · IP elásticas | <https://us-east-1.console.aws.amazon.com/ec2/home?region=us-east-1#Addresses:> |
| EC2 · Grupos de seguridad | <https://us-east-1.console.aws.amazon.com/ec2/home?region=us-east-1#SecurityGroups:> |
| RDS | <https://us-east-1.console.aws.amazon.com/rds/home?region=us-east-1#databases:> |
| API Gateway (`hotelgo-taxi-api`) | <https://us-east-1.console.aws.amazon.com/apigateway/main/develop/routes?api=amqhepkll7&region=us-east-1> |
| Lambda | <https://us-east-1.console.aws.amazon.com/lambda/home?region=us-east-1#/functions> |
| Bucket de fotos | <https://us-east-1.console.aws.amazon.com/s3/buckets/hotelgo-fotos-058264519009?region=us-east-1> |
| Logs (CloudWatch) | <https://us-east-1.console.aws.amazon.com/cloudwatch/home?region=us-east-1#logsV2:log-groups> |
| Firebase · Resumen | <https://console.firebase.google.com/project/hotelgo-89e15/overview> |
| Firebase · Usuarios | <https://console.firebase.google.com/project/hotelgo-89e15/authentication/users> |
| Firebase · Firestore | <https://console.firebase.google.com/project/hotelgo-89e15/firestore> |
| Firebase · Configuración | <https://console.firebase.google.com/project/hotelgo-89e15/settings/general> |
| Firebase · Cloud Messaging | <https://console.firebase.google.com/project/hotelgo-89e15/settings/cloudmessaging> |
| Google Cloud · Federación de identidades | <https://console.cloud.google.com/iam-admin/workload-identity-pools?project=hotelgo-89e15> |
| Google Cloud · APIs | <https://console.cloud.google.com/apis/library?project=hotelgo-89e15> |
| Cloud Shell | <https://shell.cloud.google.com/?project=hotelgo-89e15> |
| Contraseñas de aplicación de Google | <https://myaccount.google.com/apppasswords> |
| Repo web | <https://github.com/SergioAnderson123/HotelGo-TaxiService> |
| Repo app | <https://github.com/Bearserker10029/HotelGo> |
| Contrato de la API | [`API.md`](API.md) |
| Arquitectura y traspaso por fases | [`docs/ARQUITECTURA_INTEGRACION.md`](ARQUITECTURA_INTEGRACION.md) |
| Plan de pruebas | [`docs/PLAN_DE_PRUEBAS.md`](PLAN_DE_PRUEBAS.md) |
