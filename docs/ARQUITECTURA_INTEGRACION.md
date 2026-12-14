# Integración HotelGo (app Android) ↔ Web de gestión de taxistas

Propuesta de arquitectura y guía de continuación. Fases 0 y 1 hechas; fases 2 a 5 pendientes (ver sección 0).

## 0. Estado actual y guía para continuar (Fases 2 a 5)

Actualizado el 16-nov-2026 tras terminar las Fases 0 y 1. **Quien continúe debe leer esta sección completa antes de tocar código.**

### 0.1 Qué está hecho

| Fase | Estado | Resumen |
|---|---|---|
| 0 | **Hecha** | HTTPS por API Gateway, app Web en Firebase, validación de ID tokens, capa de red en la app. |
| 1 | **Hecha** | Flujo completo del huésped contra la API: pedir taxi, seguimiento, QR, cancelar y calificar. Probado de punta a punta en el emulador Pixel 4. |
| 2 | **Backend hecho / App en curso** | Backend: autorización por dueño para `TAXISTA` (solo ve los suyos y `SOLICITADO` si está `HABILITADO`; 403 si `PENDIENTE`/`DESHABILITADO`), `marcaAuto`/`modeloAuto`/`colorAuto` en `Taxista`, web y `TaxistaResponse`, y `ViajeTaxistaTest`. Falta conectar las pantallas `driver/` de la app. |
| 3 | **Código hecho / sin desplegar** | Backend (dispositivos + eventos de viaje + relay), Lambda `notificar-fcm` y app (FCM) implementados y con pruebas. Falta crear la Lambda en AWS con la clave de Firebase y configurar `PUSH_RELAY_*` en la EC2. |
| 5 | **Parcial: código hecho** | Backend: filtro `X-Origin-Verify`, límite de uso por IP (429), expiración de servicios sin taxista y limpieza de dispositivos, con pruebas. Falta configurar el gateway y la EC2 (ver 0.5), cerrar RDS y puerto 22, `ADMIN_HOTEL`. |
| 4 | **Código hecho / sin desplegar** | Lambda `procesar-foto` (subida firmada, validación, EXIF fuera, miniatura), `POST /api/fotos/presign` y `/migrar`, validación de `fotoUrl`, registro web que sube a S3 con respaldo a base64. Falta crear el bucket y la Lambda en AWS (ver `infra/lambda/procesar-foto/README.md`). |

**Fase 0 (detalle)**

| Entrega | Detalle |
|---|---|
| HTTPS | API Gateway `hotelgo-taxi-api` (HTTP API, etapa `$default`, ruta `ANY /{proxy+}`) → `http://35.173.39.26:8080/{proxy}`. URL: `https://amqhepkll7.execute-api.us-east-1.amazonaws.com`. El servidor usa `PUBLIC_URL`, cookies `Secure` y redirecciones relativas (`server.tomcat.use-relative-redirects`) para no filtrar la IP interna. |
| App Web en Firebase | "HotelGo Taxi Web" en `hotelgo-89e15`; la configuración `FIREBASE_*` está en `/etc/hotelgo.env` de la EC2. |
| ID token de Firebase | `FirebaseTokenService` (firma, emisor, audience, vigencia) + `FirebaseAuthService` (rol: `TAXISTA`, `SUPERADMIN` o `CLIENTE`; los roles por correo exigen correo verificado). `/api/auth/firebase` exige `Authorization: Bearer <idToken>`. |
| Capa de red (app) | Paquete `com.example.hotelgo.network`: `TaxiApi` (contrato de `docs/API.md`), `ApiClient`, `AuthInterceptor` (agrega el ID token y reintenta una vez tras 401), DTOs. `BuildConfig.TAXI_API_BASE_URL`. |

**Fase 1 (detalle)**

| Pieza | Qué hace |
|---|---|
| Backend: dueño del viaje | `servicios_taxi.cliente_uid` guarda el UID de Firebase de quien pidió el taxi. Un huésped (`CLIENTE`) solo lista, ve y cancela **sus** viajes (404 si es ajeno). Un huésped no puede ejecutar acciones de taxista (`resolverTaxistaId` lanza 403 si el rol es `CLIENTE`). Un taxista no puede cancelar ni calificar. |
| Backend: calificar | Un huésped solo califica a quien hizo **su** viaje ya `FINALIZADO` (identificado por `referenciaServicio` = `codigoReserva`) y una sola vez por viaje (409 si ya calificó). |
| App: `ClientTaxiViewModel` | Pide el taxi con `POST /api/viajes`, consulta `GET /api/viajes/{id}` cada 5 s, cancela con `POST /{id}/cancelar` y califica con `POST /taxistas/{id}/calificaciones`. Ya no hay simulación. |
| App: `ViajeMapper` | Traduce `ViajeDto` a `TaxiService`: estados (`EN_CAMINO` → `"EN CAMINO"`), datos del taxista, QR y ETA calculada con la ubicación real (haversine a 25 km/h). |
| App: pantallas | Seguimiento (botón "Cancelar servicio" solo mientras se puede, mapa con la posición real del taxi, etiqueta "Ubicación en vivo"), QR (el código lo emite el servidor), calificación (con comentario) y notas para el conductor. |
| Tests | Web: 37 (`ViajeHuespedTest`: propiedad y calificación). App: 93 (`TaxiApiTest`, `ViajeMapperTest`). |

### 0.2 Cómo probar en local (lo que usamos en la Fase 1)

1. **Backend local** (MySQL local y Java 17):
   `./mvnw spring-boot:run` desde `HotelGo-TaxiService`. El seed (`db/seed.sql`) trae un superadmin y taxistas de prueba; las contraseñas de desarrollo están documentadas en ese archivo.
2. **App contra tu PC:** instala con
   `./gradlew :app:installDebug -PtaxiApiUrl=http://10.0.2.2:8080/`
   (`10.0.2.2` es tu PC visto desde el emulador). Sin la propiedad, la app apunta al API Gateway de la nube.
3. **Android 17 (API 37) bloquea la red local.** Sin el permiso `ACCESS_LOCAL_NETWORK` la app queda en *timeout* al hablar con `10.0.2.2`. Está declarado solo en `app/src/debug/AndroidManifest.xml`; concédelo tras instalar:
   `adb shell pm grant com.example.hotelgo android.permission.ACCESS_LOCAL_NETWORK`
4. **Hacer de taxista sin app de taxista:** inicia sesión por la API con la cuenta de un taxista del seed (`POST /api/auth/login`) y usa su token en `POST /api/viajes/{id}/aceptar`, `PATCH /{id}/estado`, `PUT /{id}/ubicacion` y `POST /{id}/finalizar` (con el `codigoQr` que ve el huésped).
5. **Repetir el checkout:** el taxi solo se ofrece al hacer checkout de una reserva "hospedado". Tras un checkout la reserva queda "Completada" (también en Firestore). Para repetir la prueba sin cerrar sesión: `adb shell run-as com.example.hotelgo rm -f files/reservas_cliente.json files/checkouts_cache.json`, cierra la app y ábrela. Ojo: **cada prueba deja documentos de prueba en Firestore** (colección `viajes`, reseñas, notificaciones).

### 0.3 Decisiones y trampas que conviene saber

- **Doble escritura temporal.** Al pedir el taxi la app también guarda el pedido en la colección `viajes` de Firestore, porque la app del taxista actual lee de ahí. **Se retira en la Fase 2**, cuando el taxista use la API (ver `ViajeFirestore` y los `ViajeFirestore.guardar/actualizarEstado` en `ClientTaxiViewModel`).
- **Marca y modelo del auto.** Ya están en `taxistas` (`marca_auto`, `modelo_auto`, `color_auto`), en el registro/edición web y en `TaxistaResponse` (`marcaAuto`, `modeloAuto`, `colorAuto`). En la app basta con leerlos en `TaxistaDto` / `ViajeMapper`.
- **Fotos del taxista** llegan como `data:image/...;base64` o URL; `util/ImageLoader` las decodifica. Migrar a S3 es la Fase 4.
- **El admin de hotel** (`AdminTaxisFragment`, `TaxiRepository.getHotelServices()`) sigue con datos estáticos. Falta un rol `ADMIN_HOTEL` en `Rol` y filtrar `GET /api/viajes` por hotel (hoy el viaje guarda `hotelNombre`; conviene un `hotel_id` real).
- **Hoteles.** La app los identifica por un id numérico local y la API por nombre y coordenadas. Alinear con `/api/hoteles` cuando se migre el admin.
- **ETA.** La API no la calcula: la estima la app a partir de la ubicación. Si se quiere mejor precisión, calcularla en el servidor.
- **Seguimiento por polling** (5 s). Es suficiente por ahora; ver la sección 5 para alternativas.
- **Credenciales: nada de secretos en el repo.** `/etc/hotelgo.env` de la EC2 tiene `JWT_SECRET`, la base y la configuración de Firebase. La llave SSH y las contraseñas se piden al equipo.
- **EC2 y RDS comparten cuenta con el proyecto IoT** (nombres `hotelgo-iot` y `database-iot`). El RDS y el puerto 22 siguen abiertos a `0.0.0.0/0`; cerrarlos es parte de la Fase 5 y lo hace una persona en la consola.
- **Despliegue:** `KEY=<ruta a la llave> ./infra/deploy/deploy-ec2.sh` (sube el `.jar`, reinicia el servicio y conserva `/etc/hotelgo.env`). El backend con los cambios de la Fase 1 **ya está desplegado** en la EC2 (16-nov-2026, 22:24 UTC; la columna `cliente_uid` se creó sola en el RDS).

### 0.4 Guía por fase

**Fase 2: flujo del taxista**
- El login del taxista usa `TaxiApi.loginFirebase()` (`POST /api/auth/firebase`): devuelve `habilitado`, `estado` y `perfil`. Un taxista `PENDIENTE` debe ver "pendiente de aprobación". Hoy la app deja elegir "Soy taxista" sin validar nada.
- Pedidos disponibles: `GET /api/viajes?estado=SOLICITADO`; aceptar: `POST /{id}/aceptar` (409 si otro lo tomó); estados y ubicación (cada ~5 s) con `PATCH /{id}/estado` y `PUT /{id}/ubicacion`; cerrar con el QR escaneado: `POST /{id}/finalizar`; historial: `GET /api/viajes?taxistaId=`.
- Clases a reemplazar: `driver/` (`HomeFragment`, `ActiveTripFragment`, `NewTripWorker`), `DriverTripRepository` (hoy datos de ejemplo en Room) y `ViajeFirestore.obtenerDisponibles`. Cuando termine, borrar la doble escritura a Firestore.
- El taxista autenticado con token no envía `taxistaId` en el body (el servidor lo deduce).

**Fase 3: notificaciones push** (implementada; falta desplegar la Lambda y probar con celular)
- **Se eligió un relay por Lambda y no SNS:** Spring, tras confirmar el cambio del viaje (`@TransactionalEventListener` + `@Async`, paquete `push/`), hace un POST HTTPS a la Function URL de la Lambda `notificar-fcm` con la cabecera secreta `X-Push-Secret`. Así la EC2 (que no tiene rol IAM) no necesita credenciales de AWS ni de Firebase. La Lambda (`infra/lambda/notificar-fcm`) es la única que guarda la cuenta de servicio de Firebase (variable de entorno o SSM SecureString), llama a FCM HTTP v1 y devuelve los tokens inválidos para que Spring los borre. Usa el rol `LabRole`.
- Tabla `dispositivos(firebase_uid, fcm_token, plataforma, actualizado)` y `POST`/`DELETE /api/dispositivos` (ver `docs/API.md`).
- Mensajes **de datos** (no `notification`): la app decide cómo mostrarlos. `HotelGoMessagingService` → `PushRouter` → `ClientNotifications`/`DriverNotifications`. Con la app a la vista el huésped no recibe el push (su pantalla de seguimiento ya avisa); el taxista sí (id fijo: reemplaza al aviso de `NewTripWorker`, no se duplica).
- La app registra el token al abrir `ClientActivity`/`DriverActivity` y lo quita al cerrar sesión (`Sesion.cerrar`). Admin y superadmin no se registran.
- Config en la EC2: `PUSH_RELAY_URL` y `PUSH_RELAY_SECRET` en `/etc/hotelgo.env`. Sin `PUSH_RELAY_URL` solo se registra en el log lo que se enviaría.
- Pasos de despliegue de la Lambda: `infra/lambda/notificar-fcm/README.md`. La clave de la cuenta de servicio (Firebase → Configuración del proyecto → Cuentas de servicio) la pega una persona del equipo directo en la Lambda; nunca va en el repo ni en un chat.

**Fase 4: fotos en S3** (implementada; falta crear el bucket y la Lambda)
- La EC2 no tiene credenciales de AWS, así que **la Lambda firma las subidas** (POST prefirmado con límite de 5 MB y tipo de imagen) y procesa lo subido; Spring solo la llama por HTTPS con una cabecera secreta (igual que en push). Los clientes suben directo a S3.
- Bucket: `raw/` (subidas sin procesar, nunca públicas) y `pub/` (JPEG procesado de 1280 px y miniatura de 320 px; lectura pública solo de `pub/*`, con ids no adivinables). La base guarda la URL pública, no el base64.
- Transición: `FotoUrlPolicy` acepta todavía base64 y https externos (`FOTOS_PERMITIR_BASE64`, `FOTOS_PERMITIR_EXTERNAS`); `POST /api/fotos/migrar` mueve lo existente. El panel de admin sigue editando la URL como texto.
- La app Android ya carga `https://` (`ImageLoader`); podría usar `_thumb` para ahorrar datos.

**Fase 5: endurecimiento**
- Cabecera secreta `X-Origin-Verify` (API Gateway la agrega, Spring la exige) para que la EC2 solo atienda por el gateway.
- Rol `ADMIN_HOTEL`, cerrar RDS y puerto 22 (solo el grupo de seguridad de la EC2 y la IP del equipo), límites de uso, tareas programadas, rotar contraseñas (Gmail y RDS).

### 0.4 bis Pendientes para terminar las Fases 3, 4 y 5 (traspaso)

Todo el **código** de las Fases 3, 4 y 5 está hecho, probado y desplegado en la EC2. Lo que falta son pasos **en la consola de AWS / Google** que son de seguridad y los hace una persona (los secretos nunca van en el repo ni en el chat):

| # | Qué | Dónde / cómo | Estado |
|---|---|---|---|
| 1 | **Fotos: lectura pública de `pub/` y CORS del bucket** `hotelgo-fotos-058264519009` | S3 → Permisos: desmarcar las 2 opciones de "políticas de bucket" del bloqueo de acceso público; pegar la política y el CORS de `infra/lambda/procesar-foto/README.md` (paso 1) | Pendiente. Sin esto la web sube la foto pero no se ve |
| 2 | Probar fotos de punta a punta | Registrar un taxista desde `/registro-taxista` con fotos; comprobar que `fotoUrl` es una URL de S3. Después, como superadmin, `POST /api/fotos/migrar` y poner `FOTOS_PERMITIR_BASE64=false` en `/etc/hotelgo.env` | Pendiente (depende de 1) |
| 3 | **`X-Origin-Verify`** | Ver el orden en la sección 0.5 ("Activar `X-Origin-Verify`"): primero el gateway, después `ORIGIN_VERIFY_SECRET` | Pendiente |
| 4 | **Cerrar RDS y puerto 22** | Ver "Estado de los grupos de seguridad" en 0.5. Avisar antes al dueño del proyecto IoT (comparte el RDS) | Pendiente |
| 5 | **Rotar contraseñas** (RDS y Gmail) | Cambiarlas en AWS / Google y correr `KEY=<llave> ./infra/deploy/rotar-credenciales.sh` | Pendiente |
| 6 | Probar el push con un taxista real | Taxista `HABILITADO` en línea en la app + otra cuenta pidiendo un taxi; debe llegar "Nuevo servicio" (la Lambda `notificar-fcm` ya está probada con un celular real) | Pendiente |
| 7 | Rol `ADMIN_HOTEL` | Backend listo (`Rol.ADMIN_HOTEL`, `hotel_id` en `servicios_taxi` y `usuarios`, filtro por hotel en `GET /api/viajes` y `GET/POST /api/viajes/{id}`). Falta conectar el admin de la app Android (`AdminTaxisFragment`, `TaxiRepository.getHotelServices()`) | Backend hecho / App pendiente |

Recursos creados en AWS (cuenta del Learner Lab): Lambdas `notificar-fcm` y `procesar-foto` (rol `LabRole`, Function URL con cabecera secreta, variables de entorno propias), bucket `hotelgo-fotos-058264519009` con desencadenador S3 en `raw/`, y la federación Google ↔ AWS (pool `aws-lambda` en `hotelgo-89e15`) que permite a `notificar-fcm` enviar a FCM sin clave. Los secretos `PUSH_SECRET` y `FOTOS_SECRET` están en las Lambdas y en `/etc/hotelgo.env`; si se pierden, se generan nuevos y se cambian en ambos lados.

### 0.5 Pendientes conocidos de la Fase 0

- Cabecera `X-Origin-Verify`, y cerrar RDS y puerto 22 (Fase 5).
- Estado de los grupos de seguridad (16-nov-2026): `launch-wizard-1` (EC2) deja entrar `22` y `8080` desde `0.0.0.0/0`; `rds-iot` deja entrar `3306` desde `0.0.0.0/0`. El `8080` debe seguir abierto hasta implementar `X-Origin-Verify` (API Gateway no está dentro de la VPC). Los otros dos se restringen: `3306` solo desde el grupo `launch-wizard-1` y `22` solo desde la IP de quien administra.
- **IP del cliente detrás del gateway:** el API Gateway (HTTP API) **no envía `X-Forwarded-For`**: manda `Forwarded: by=<nodo>;for=<lo que escribió el cliente>,for=<IP real>;...` y descarta las cabeceras falsificadas. El límite de uso toma el **último** `for=` (verificado en producción el 16-nov-2026); la IP de la conexión (`by=`) cambia en cada llamada y no sirve.
- **Activar `X-Origin-Verify` (orden importa):** 1) en API Gateway → `hotelgo-taxi-api` → Integraciones → la integración de `ANY /{proxy+}` → Editar → *Asignación de parámetros* → agregar `overwrite:header.X-Origin-Verify` con un secreto largo (`openssl rand -hex 32`); 2) recién después poner el mismo valor en `ORIGIN_VERIFY_SECRET` de `/etc/hotelgo.env` y reiniciar. Si se hace al revés, el servidor bloquea al propio gateway. Para desactivarlo, vaciar la variable y reiniciar.
- Rotación de contraseñas: se cambia en AWS (RDS) o en Google (contraseña de aplicación de Gmail) y enseguida se corre `KEY=<llave> ./infra/deploy/rotar-credenciales.sh`, que las pide por teclado y actualiza `/etc/hotelgo.env`. La contraseña de Gmail antigua sigue en el commit `0b9b1df` del historial: basta con revocarla en Google.

## 1. Punto de partida (antes de la Fase 0)

| Pieza | Hoy |
|---|---|
| Web de taxistas | Spring Boot en EC2 (`35.173.39.26:8080`, HTTP) + MySQL en RDS. API REST con `protect-all-api` activo. |
| App Android | Firebase Auth + Firestore. **No llama a la API.** El pedido de taxi se guarda en la colección `viajes` de Firestore y un hilo simula asignación y estados; los taxistas y el historial son datos de ejemplo (Room). El código ya marca los puntos de enganche: *"Mientras no exista la API REST…"*, *"Vendrán de la API REST de gestión de taxistas"*. |
| Firebase | Proyecto `hotelgo-89e15` (plan Spark): solo app Android registrada; Email/Password y Google habilitados; sin Realtime Database. |
| AWS (Learner Lab) | EC2 `hotelgo-iot` (Elastic IP), RDS `database-iot`. Lambda, API Gateway, S3, SNS, SQS, DynamoDB, EventBridge y CloudFront abren en la consola (no se probó crear recursos). Hay 5 funciones Lambda y 1 tema SNS de otro proyecto (IoT). |

Problemas que la integración debe resolver: dos fuentes de verdad para los viajes, identidad no verificada en `/api/auth/firebase`, HTTP sin cifrar (Android 9+ lo bloquea), fotos guardadas como base64 en MySQL, sin notificaciones push, sin dueño en los viajes (cualquier usuario autenticado puede leer cualquier viaje).

## 2. Principios

1. **Una sola fuente de verdad por dato.** MySQL (vía la API): conductores, viajes, calificaciones. Firestore: reservas, hoteles, chat, cuentas de la app.
2. **Firebase Auth es la identidad de todos** (huésped, taxista, admin). La API no emite credenciales propias para la app: valida el **ID token de Firebase** en cada llamada.
3. **La API decide los permisos**, no la app: el rol sale del servidor, no de lo que el usuario elija en la pantalla.
4. **Servicios gestionados donde dan valor real** (HTTPS, push, archivos); no se agrega un servicio solo por usarlo.
5. **La capa web sigue sin estado** (sesiones en JDBC + tokens), así que se puede escalar horizontalmente sin reescribir.

## 3. Arquitectura propuesta

```
 App Android ──HTTPS──► API Gateway (HTTP API) ──► EC2: Spring Boot ──► RDS MySQL
   │  (ID token Firebase)        │  cabecera secreta       │   ├─► S3 (fotos, URLs prefirmadas)
   │                             │  X-Origin-Verify        │   └─► SNS topic "viajes-eventos"
   ├──► Firestore (reservas, chat, hoteles)                                   │
   └◄── FCM push ◄─────────────── Lambda notificar-fcm ◄──────────────────────┘
 Web admin / conductor ──HTTPS──► (mismo API Gateway)           S3 ──evento──► Lambda procesar-foto
                                                    EventBridge ──cron──► Lambda tareas-programadas
```

### 3.1 Identidad y roles
- Spring Security como *resource server*: valida firma con las claves públicas de Firebase, `iss = https://securetoken.google.com/hotelgo-89e15` y `aud = hotelgo-89e15` (hay que agregar el validador de `aud`; Spring no lo hace solo).
- Rol resuelto en el servidor: UID vinculado a un `taxista` → `TAXISTA` (con su estado `PENDIENTE/HABILITADO/DESHABILITADO`); correo en la lista de superadmins → `SUPERADMIN`; admin de hotel según la tabla de usuarios; cualquier otro → `CLIENTE`.
- Un taxista no habilitado recibe 403 en las operaciones de conductor. La app muestra "pendiente de aprobación" con ese dato (hoy el taxista se autodeclara en la app sin validar).
- Los JWT propios y el login por formulario se mantienen **solo** para el panel web.

### 3.2 Modelo de datos (cambios mínimos)
- `viajes`: `cliente_uid` (Firebase), `hotel_id` (FK a `hoteles`), `codigo_qr` guardado con hash, índice `(estado, fecha_solicitud)`.
- Autorización por dueño: el cliente ve solo sus viajes; el taxista, los suyos y los `SOLICITADO`; el admin de hotel, los de su hotel; el superadmin, todos.
- Nueva tabla `dispositivos(firebase_uid, fcm_token, plataforma, actualizado)`.
- Fotos: guardar la **clave S3**, no base64.

### 3.3 Flujo de un viaje
1. Huésped hace checkout → `POST /api/viajes` (reserva, hotel, aeropuerto con coordenadas). Idempotente por `codigoReserva`.
2. La API publica `viaje.solicitado` en SNS → Lambda envía push a los taxistas habilitados.
3. Taxista acepta (`POST /viajes/{id}/aceptar`, ya atómico) → push al huésped.
4. `EN_CAMINO` / `EN_TRASLADO`; la ubicación se envía cada ~5 s por `PUT /ubicacion`; el cliente consulta cada 5–10 s (con `ETag` para ahorrar datos).
5. Finaliza con el QR escaneado → `FINALIZADO` → el huésped puede calificar (`POST /taxistas/{id}/calificaciones`).

### 3.4 HTTPS sin comprar dominio
API Gateway (HTTP API) con integración `HTTP_PROXY` hacia la Elastic IP da una URL `https://xxxx.execute-api.us-east-1.amazonaws.com` con TLS gestionado. Sirve a la app **y** al panel web (cookies `Secure`). Para evitar que se llame a la EC2 saltándose el gateway, el gateway agrega una cabecera secreta (`X-Origin-Verify`) que Spring exige. CloudFront con origen HTTP es la alternativa equivalente.

## 4. ¿Para qué usar Lambda? (veredicto honesto)

| Caso | Lambda | Por qué |
|---|---|---|
| **Push FCM** al cambiar el estado de un viaje | **Sí, el mejor caso** | Firebase Cloud Functions exige plan Blaze; el proyecto está en Spark. Una Lambda suscrita a SNS llama a FCM HTTP v1 sin tocar el plan. La credencial de servicio va en SSM Parameter Store (SecureString), no en el código. Desacopla la API: si FCM falla, el viaje no. |
| **Procesar fotos** subidas a S3 (documentos del conductor) | **Sí** | La subida va directo a S3 con URL prefirmada (adiós al base64 en MySQL). Un evento `ObjectCreated` dispara una Lambda que valida tipo/tamaño y genera miniaturas. Opcional: Rekognition para comprobar que la placa de la foto coincide (verificar si el laboratorio lo permite). |
| **Tareas programadas** (cancelar `SOLICITADO` viejos, resumen diario al admin) | Opcional | EventBridge Scheduler → Lambda. Si solo es una consulta SQL, `@Scheduled` dentro de Spring es más simple; Lambda conviene si se quiere que corra aunque la EC2 esté caída. |
| Ingesta de ubicaciones en alta frecuencia (DynamoDB con TTL) | Más adelante | Solo si crecen los viajes simultáneos; hoy MySQL aguanta. |
| Reemplazar el backend Spring por Lambdas | **No** | Reescritura sin beneficio para este alcance. |
| Correos de aprobación por SES | Dudoso | SES suele estar en modo restringido; el SMTP actual funciona. |

Nota de Learner Lab: las funciones deben usar el rol `LabRole` existente (no se pueden crear roles) y conviene no meter las Lambdas en la VPC del RDS (agrega complejidad); que hablen con la API o con SNS/S3.

## 5. Escalabilidad (más allá del laboratorio)
- Web sin estado → varias EC2 detrás de un ALB con Auto Scaling, o contenedor en ECS Fargate.
- RDS Multi-AZ + réplica de lectura para listados; índice en `(estado, fecha_solicitud)`.
- Ubicaciones en DynamoDB/ElastiCache; SQS como búfer de eventos; WebSocket/SSE en lugar de polling.
- Observabilidad: Actuator `/actuator/health`, CloudWatch Logs y alarmas (CPU, 5xx, conexiones RDS).

## 6. Hoja de ruta

| Fase | Entrega | Dónde |
|---|---|---|
| 0 ✅ | API Gateway HTTPS; app Web en Firebase; validar ID token en el servidor; Retrofit/OkHttp + `BASE_URL` en la app | Web + AWS + App |
| 1 ✅ | Flujo del huésped: pedir taxi, seguimiento, QR, calificación contra la API (se retira la simulación) | App |
| 2 | Flujo del taxista: login con estado de aprobación, lista de pedidos, aceptar, ubicación, finalizar; historial real | App |
| 3 | Push: tabla `dispositivos`, SNS + Lambda `notificar-fcm` | Web + AWS + App |
| 4 | Fotos en S3 + Lambda `procesar-foto` | Web + AWS |
| 5 | Endurecimiento: autorización por dueño, cerrar RDS y puerto 22, límites de uso, tareas programadas | Web + AWS |

## 7. Riesgos y decisiones abiertas
- **Cuotas y sesiones del Learner Lab:** revisar el Readme del laboratorio (servicios permitidos, créditos, qué pasa con las instancias al cerrar la sesión). No se verificó qué recursos se pueden *crear*, solo que las consolas abren.
- **Lab 6 del curso** usa la colección `viajes` de Firestore; conviene acordar con el profesor si se conserva como espejo mientras se migra.
- **Contratos con Luis:** `docs/API.md` pasa a ser el contrato; los cambios (`cliente_uid`, `hotel_id`, ID token) deben acordarse antes de tocar la app.
- **Credencial de FCM:** requiere una cuenta de servicio del proyecto Firebase; se guarda solo en SSM, nunca en el repo.

## Fuentes
- [Verify ID tokens (Firebase)](https://firebase.google.com/docs/auth/server/verify-id-tokens)
- [Firebase Authentication con Spring Cloud GCP](https://googlecloudplatform.github.io/spring-cloud-gcp/5.4.1/reference/html/security-firebase.html)
- [Send a message using FCM HTTP v1 API](https://firebase.google.com/docs/cloud-messaging/send/v1-api)
- [Autenticación de servidor para FCM](https://firebase.google.cn/docs/cloud-messaging/auth-server)
- [API Gateway: integraciones HTTP proxy (CDK)](https://docs.aws.amazon.com/cdk/api/latest/docs/aws-apigatewayv2-integrations-readme.html)
- [Desplegar FastAPI en EC2 con HTTPS vía API Gateway (ejemplo)](https://dev.to/blumenbluu/how-i-deployed-fastapi-to-ec2-with-https-using-api-gateway-2gb5)
- [AWS Academy Learner Lab: restricciones](https://deepwiki.com/wongcyrus/aws-cdk-hack-for-aws-academy-learner-lab/1.2-aws-academy-learner-lab-constraints)

## 8. Limitaciones conocidas
- **Contraseña del conductor en dos sitios.** Al registrarse en la web, la misma contraseña se guarda en MySQL y en Firebase Auth. Si el conductor la cambia después (p. ej. con "¿Olvidaste tu contraseña?" de la app, que usa Firebase), la de MySQL queda con la anterior. La app sigue funcionando (si la web rechaza la contraseña, entra por Firebase y la API vuelve a comprobar su estado), pero el perfil web seguiría pidiendo la antigua. Mejora futura: restablecimiento propio en la web que actualice ambas.
- **Caída de la web de taxistas.** El inicio de sesión de la app espera como máximo 8 s a la API de taxistas y, si no responde, continúa por Firebase: huéspedes y administradores no se ven afectados. Un conductor sí necesita la API para validar su estado de aprobación.
