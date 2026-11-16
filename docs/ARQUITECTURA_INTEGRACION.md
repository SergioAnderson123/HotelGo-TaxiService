# Integración HotelGo (app Android) ↔ Web de gestión de taxistas

Propuesta de arquitectura. Estado base verificado el 16-nov-2026.

## 0. Estado de la Fase 0 (16-nov-2026)

| Entrega | Estado |
|---|---|
| HTTPS | **Hecho.** API Gateway `hotelgo-taxi-api` (HTTP API, etapa `$default`) → `http://35.173.39.26:8080/{proxy}`. URL: `https://amqhepkll7.execute-api.us-east-1.amazonaws.com`. El servidor usa `PUBLIC_URL`, cookies `Secure` y redirecciones relativas para no filtrar la IP interna. |
| App Web en Firebase | **Hecho.** "HotelGo Taxi Web" en `hotelgo-89e15`; la configuración `FIREBASE_*` está en `/etc/hotelgo.env` de la EC2. |
| Validar ID token de Firebase en el servidor | **Hecho.** `FirebaseTokenService` + `FirebaseAuthService` (rol `CLIENTE` nuevo); `/api/auth/firebase` ya no confía en el correo del body. 28 pruebas pasan. |
| Capa de red en la app | **Hecho.** Paquete `network` (Retrofit + OkHttp + interceptor con el ID token y reintento tras 401), `BuildConfig.TAXI_API_BASE_URL`, HTTP bloqueado salvo emulador. 5 pruebas con servidor falso; las 86 pruebas unitarias pasan. Aún no se usa en pantallas (Fase 1). |
| Pendiente de esta fase | Cabecera secreta `X-Origin-Verify` para que la EC2 solo atienda por el gateway (hoy el puerto 8080 sigue abierto), y cerrar RDS y puerto 22. |

## 1. Punto de partida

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
| 0 | API Gateway HTTPS; app Web en Firebase; validar ID token en el servidor; Retrofit/OkHttp + `BASE_URL` en la app | Web + AWS + App |
| 1 | Flujo del huésped: pedir taxi, seguimiento, QR, calificación contra la API (se retira la simulación) | App |
| 2 | Flujo del taxista: login con estado de aprobación, lista de pedidos, aceptar, ubicación, finalizar; historial real | App |
| 3 | Push: tabla `dispositivos`, SNS + Lambda `notificar-fcm` | Web + AWS + App |
| 4 | Fotos en S3 + Lambda `procesar-foto` | Web + AWS |
| 5 | Endurecimiento: autorización por dueño, cerrar RDS y puerto 22, límites de uso, tareas programadas | Web + AWS |

## 7. Riesgos y decisiones abiertas
- **Cuotas y sesiones del Learner Lab:** revisar el Readme del laboratorio (servicios permitidos, créditos, qué pasa con las instancias al cerrar la sesión). No se verificó qué recursos se pueden *crear*, solo que las consolas abren.
- **Lab 6 del curso** usa la colección `viajes` de Firestore; conviene acordar con el profesor si se conserva como espejo mientras se migra.
- **Contratos con Luis:** `API.md` pasa a ser el contrato; los cambios (`cliente_uid`, `hotel_id`, ID token) deben acordarse antes de tocar la app.
- **Credencial de FCM:** requiere una cuenta de servicio del proyecto Firebase; se guarda solo en SSM, nunca en el repo.

## Fuentes
- [Verify ID tokens (Firebase)](https://firebase.google.com/docs/auth/server/verify-id-tokens)
- [Firebase Authentication con Spring Cloud GCP](https://googlecloudplatform.github.io/spring-cloud-gcp/5.4.1/reference/html/security-firebase.html)
- [Send a message using FCM HTTP v1 API](https://firebase.google.com/docs/cloud-messaging/send/v1-api)
- [Autenticación de servidor para FCM](https://firebase.google.cn/docs/cloud-messaging/auth-server)
- [API Gateway: integraciones HTTP proxy (CDK)](https://docs.aws.amazon.com/cdk/api/latest/docs/aws-apigatewayv2-integrations-readme.html)
- [Desplegar FastAPI en EC2 con HTTPS vía API Gateway (ejemplo)](https://dev.to/blumenbluu/how-i-deployed-fastapi-to-ec2-with-https-using-api-gateway-2gb5)
- [AWS Academy Learner Lab: restricciones](https://deepwiki.com/wongcyrus/aws-cdk-hack-for-aws-academy-learner-lab/1.2-aws-academy-learner-lab-constraints)
