# API REST — Sistema de Gestión de Taxistas

Base URL (local): `http://localhost:8080/api`

Todas las respuestas son JSON. Las fechas van en formato ISO-8601 (`YYYY-MM-DD` para fechas, `YYYY-MM-DDTHH:mm:ss` para fecha-hora).

---

# Autenticación Firebase + API REST (Flujo Web y App Móvil)

1. **Creación (Web - `/registro-taxista`)**: El sistema web crea la cuenta (correo y contraseña) directamente en **Firebase Authentication** mediante el SDK de Firebase y registra los datos personales, fotos y vehículo vinculados al identificador único **`firebaseUid`** en estado `PENDIENTE`.
2. **Aprobación (Web - `/aprobaciones`)**: El Superadmin revisa el expediente y cambia su estado a `HABILITADO` (`PATCH /api/taxistas/{id}/estado`).
3. **Ingreso (App Móvil)**: La app móvil autentica al conductor en **Firebase Authentication** y consulta a esta API REST usando su `firebaseUid` (o su `correo`) para verificar si ya fue aprobado (`"estado": "HABILITADO"` / `"habilitado": true`).

---

## GET `/taxistas/uid/{firebaseUid}` (o `/taxistas/firebase/{firebaseUid}`)

Consulta el perfil y el estado de aprobación de un taxista a partir del **UID único** generado por Firebase Authentication.

**Respuesta `200 OK`**

```json
{
  "id": 1,
  "firebaseUid": "f8K9mP2xQ7vL3nR5tY1wZ4cB6jH8",
  "nombres": "Carlos",
  "apellidos": "Quispe Mamani",
  "tipoDocumento": "DNI",
  "numeroDocumento": "72845190",
  "fechaNacimiento": "1990-05-12",
  "correoElectronico": "carlos.quispe@gmail.com",
  "telefono": "+51987654321",
  "domicilio": "Av. Los Álamos 123, Cusco",
  "fotoUrl": "https://example.com/fotos/carlos.jpg",
  "placaAuto": "V2C-452",
  "marcaAuto": "Toyota",
  "modeloAuto": "Corolla",
  "colorAuto": "Blanco",
  "fotoAutoUrl": "https://example.com/fotos/auto1.jpg",
  "estado": "HABILITADO",
  "habilitado": true,
  "fechaRegistro": "2026-09-14T23:30:00",
  "valoracionPromedio": 4.5
}
```

**Errores**: `404 Not Found` si no existe un taxista con ese `firebaseUid`.

---

## GET `/taxistas/correo/{correo}` (o `/taxistas/email/{correo}`)

Consulta el perfil y el estado de aprobación (`estado` / `habilitado`) de un taxista por su correo electrónico.
Acepta opcionalmente `?firebaseUid=<uid>` para vincular el UID de Firebase si el taxista fue creado previamente sin UID.

---

## POST `/auth/firebase`

Para la app móvil tras iniciar sesión en Firebase Authentication. La identidad **sale del ID token de Firebase**, que el servidor verifica (firma de Google, emisor `https://securetoken.google.com/hotelgo-89e15`, audience y vigencia). El `firebaseUid` y el `correo` del body **ya no se aceptan como prueba de identidad**.

**Headers**: `Authorization: Bearer <ID token de Firebase>` (en Android: `FirebaseUser.getIdToken(false)`). Sin body.

Devuelve en una sola llamada si el taxista está `habilitado`, su `estado`, su `perfil` y un token JWT propio.

**Errores**: `401` si falta el ID token o es inválido/vencido; `404` si no hay un taxista registrado con esa cuenta (el correo solo cuenta si Firebase lo marcó como verificado).

---

## Autenticación de la app con el ID token de Firebase (todas las rutas `/api/**`)

La app puede enviar el **ID token de Firebase** directamente en `Authorization: Bearer <idToken>` en cualquier llamada. El servidor decide el rol:

| Rol | Cuándo |
|---|---|
| `TAXISTA` | El UID de Firebase está vinculado a un taxista, o su correo **verificado** coincide con un taxista registrado en la web (se vincula el UID). |
| `SUPERADMIN` | Correo verificado de un superadmin de la web. |
| `ADMIN_HOTEL` | Correo verificado de un administrador de hotel aliado (`usuarios` con `rol=ADMIN_HOTEL` y `hotel_id`, o correo del hotel activo en `hoteles`). |
| `CLIENTE` | Cualquier otra cuenta de Firebase (huésped). |

Un correo sin verificar nunca otorga privilegios. Si el token es inválido, la respuesta es `401`.

---

# Autenticación JWT (Bearer Token)

La API soporta autenticación mediante **JSON Web Token (JWT - HS256)** para la aplicación móvil.

## POST `/auth/login`

Valida las credenciales del taxista (o superadmin) y devuelve el token JWT para incluirlo en las peticiones subsiguientes como header:
`Authorization: Bearer <token>`

**Request body**

```json
{
  "correo": "carlos.quispe@gmail.com",
  "password": "Taxista123!"
}
```
*(También acepta `"correoElectronico"` en lugar de `"correo"`).*

**Respuesta `200 OK`**

```json
{
  "message": "ok",
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "tokenType": "Bearer",
  "expiresIn": 86400,
  "usuarioId": 2,
  "rol": "TAXISTA",
  "nombres": "Carlos",
  "apellidos": "Quispe Mamani",
  "correo": "carlos.quispe@gmail.com",
  "taxistaId": 1,
  "redirect": "/perfil-taxista"
}
```

---

## GET `/taxistas/me` (o `/taxistas/mi-perfil`)

Obtiene el perfil completo del taxista autenticado a partir del header `Authorization: Bearer <token>`.

**Respuesta `200 OK`**

```json
{
  "id": 1,
  "nombres": "Carlos",
  "apellidos": "Quispe Mamani",
  "tipoDocumento": "DNI",
  "numeroDocumento": "72845190",
  "fechaNacimiento": "1990-05-12",
  "correoElectronico": "carlos.quispe@gmail.com",
  "telefono": "+51987654321",
  "domicilio": "Av. Los Álamos 123, Cusco",
  "fotoUrl": "https://example.com/fotos/carlos.jpg",
  "placaAuto": "V2C-452",
  "marcaAuto": "Toyota",
  "modeloAuto": "Corolla",
  "colorAuto": "Blanco",
  "fotoAutoUrl": "https://example.com/fotos/auto1.jpg",
  "estado": "HABILITADO",
  "fechaRegistro": "2026-09-14T23:30:00",
  "valoracionPromedio": 4.5
}
```

**Errores**: `401 Unauthorized` si no se envía el token Bearer o si expiró.

---

## PUT `/taxistas/me` (o `/taxistas/mi-perfil`)

Actualiza los datos personales y del vehículo del taxista autenticado con `Authorization: Bearer <token>`.

---

## POST `/taxistas`

Autoregistro de un taxista desde la aplicación web. Queda en estado `PENDIENTE` hasta que el Superadmin lo aprueba.

**Request body**

```json
{
  "nombres": "Carlos",
  "apellidos": "Quispe",
  "tipoDocumento": "DNI",
  "numeroDocumento": "72845190",
  "fechaNacimiento": "1990-05-12",
  "correoElectronico": "carlos.quispe@gmail.com",
  "telefono": "+51987654321",
  "domicilio": "Av. Los Álamos 123, Cusco",
  "fotoUrl": "https://.../foto.jpg",
  "placaAuto": "V2C-452",
  "fotoAutoUrl": "https://.../auto.jpg"
}
```

**Respuesta `201 Created`**

```json
{
  "id": 1,
  "nombres": "Carlos",
  "apellidos": "Quispe",
  "telefono": "+51987654321",
  "fotoUrl": "https://.../foto.jpg",
  "placaAuto": "V2C-452",
  "fotoAutoUrl": "https://.../auto.jpg",
  "estado": "PENDIENTE",
  "valoracionPromedio": null
}
```

**Errores**: `400` si el correo o el número de documento ya están registrados, o si falta o no es válido un campo (el cuerpo trae `message` y, para errores de formato, `errores` con el detalle por campo).

**Reglas de validación** (las mismas en `POST /taxistas`, `PUT /taxistas/{id}` y `PUT /taxistas/me`; el navegador las aplica con `static/js/validaciones.js` y el servidor siempre las repite):

| Campo | Regla |
|---|---|
| `nombres`, `apellidos` | Obligatorios; letras (con tildes y ñ), espacios, apóstrofo y guion; 2 a 60 caracteres |
| `tipoDocumento` + `numeroDocumento` | `DNI`: exactamente 8 dígitos · `CARNET_EXTRANJERIA`: 9 a 12 letras o números · `PASAPORTE`: 6 a 12 letras o números |
| `fechaNacimiento` | Anterior a hoy; mayor de 18 años y no más de 90 |
| `correoElectronico` | Formato `nombre@dominio.ext`, máx. 150; único |
| `telefono` | Dígitos, espacios y un `+` inicial; entre 9 y 15 dígitos |
| `domicilio` | 5 a 200 caracteres |
| `placaAuto` | Formato `ABC-123` (3 caracteres, guion, 3 caracteres); se guarda en mayúsculas; única |
| `marcaAuto`, `modeloAuto`, `colorAuto` | Opcionales; marca/modelo: letras, números, espacio, guion y punto (hasta 60); color: solo letras (2 a 40) |
| `password` (solo registro) | Mínimo 8 caracteres, con al menos una letra y un número |
| `fotoUrl`, `fotoAutoUrl` | Opcionales. En `PUT`, si no se envían **se conservan** las fotos actuales (la web ya no las edita por URL) |

---

## GET `/taxistas/{id}`

Consulta los datos públicos de un taxista (lo usa la app móvil para mostrar los datos del taxista asignado a un cliente).

**Respuesta `200 OK`**: mismo formato que arriba. **`404`** si no existe.

---

## GET `/taxistas/disponibles`

Lista los taxistas en estado `HABILITADO` que **no** tienen un servicio en curso (`ASIGNADO`, `EN_CAMINO` o `EN_TRASLADO`) — lo consume la app móvil para saber qué taxistas puede ofrecer.

**Respuesta `200 OK`**: arreglo de objetos con el mismo formato de `TaxistaResponse`.

---

## PATCH `/taxistas/{id}/estado`

El Superadmin habilita o deshabilita a un taxista (desde la app móvil, sección de gestión de usuarios).

**Request body**

```json
{ "estado": "HABILITADO" }
```

Valores válidos: `HABILITADO`, `DESHABILITADO`. `PENDIENTE` solo existe al autoregistrarse: intentar volver a él responde **`400`**.

**Efectos de deshabilitar** (`DESHABILITADO`, también al rechazar una solicitud `PENDIENTE`):
- La cuenta de acceso del taxista (`usuarios.activo`) queda inactiva: `POST /auth/login` responde `403` `Tu cuenta está deshabilitada…` y el portal web muestra el mismo aviso. Al volver a `HABILITADO` se reactiva.
- Deja de poder aceptar o realizar servicios (`403`) y de aparecer en `GET /taxistas/disponibles`.
- Recibe un correo avisándole. Al pasar a `HABILITADO` recibe el correo de bienvenida.

**Respuesta `200 OK`**: el taxista actualizado.

---

## POST `/taxistas/{id}/calificaciones`

La app móvil registra la calificación que el cliente le dio al taxista al finalizar el servicio.

**Request body**

```json
{
  "puntuacion": 5,
  "comentario": "Muy puntual y amable",
  "referenciaServicio": "reserva_9021"
}
```

`puntuacion` entre 1 y 5. `comentario` y `referenciaServicio` son opcionales.

**Respuesta**: `201 Created` sin body. La valoración promedio del taxista (`valoracionPromedio` en `GET /taxistas/{id}`) se recalcula automáticamente.

---

# Administradores de hotel y contraseña temporal

Solo `SUPERADMIN`. El Superadmin crea la cuenta con una **contraseña temporal** (la escribe o el servidor genera una de 10
caracteres), el administrador la recibe por correo y debe cambiarla en su primer ingreso. Mientras no la cambie, la web solo le
deja ir a `/cambiar-password` y `/api/**` responde `403` con `debeCambiarPassword: true`.

## GET `/administradores`

Lista las cuentas con `rol = ADMIN_HOTEL`: `id`, `nombres`, `apellidos`, `correo`, `telefono`, `hotelId`, `hotelNombre`, `activo`,
`debeCambiarPassword`, `fechaCreacion`.

## POST `/administradores`

```json
{ "nombres": "María Elena", "apellidos": "Rojas Vega", "correo": "maria@hotel.com",
  "telefono": "+51 987 654 321", "hotelId": 1, "passwordTemporal": "Temporal123" }
```

`telefono`, `hotelId` y `passwordTemporal` son opcionales (sin clave se genera una). **`201`**:
`{ "administrador": {…}, "passwordTemporal": "…", "correoConfigurado": true }` — la clave solo se devuelve en esta respuesta.
Envía el correo de bienvenida con la clave. **Errores**: `400` datos o clave débil, `404` hotel inexistente, `409` correo ya registrado.

## POST `/administradores/{id}/restablecer`

Body opcional `{ "passwordTemporal": "…" }`. Crea otra contraseña temporal, vuelve a exigir el cambio y la envía por correo.
Misma forma de respuesta que el alta.

## PATCH `/administradores/{id}/activo`

`{ "activo": false }` desactiva (o reactiva) la cuenta; una cuenta desactivada no puede iniciar sesión.

## POST `/auth/cambiar-password`

Usuario autenticado (administrador o superadmin; los taxistas cambian su clave en Firebase desde la app).

```json
{ "passwordActual": "la temporal", "passwordNueva": "MiClaveNueva9" }
```

La nueva debe cumplir la regla (8+ caracteres con letra y número) y ser distinta de la actual. `200` → `{ "message": "ok", "redirect": "/viajes" }`;
`400` si la actual es incorrecta o la nueva no cumple. `POST /auth/login` también devuelve `debeCambiarPassword`.

---

# Servicio de taxi (hotel → aeropuerto)

Flujo del servicio gratuito que el cliente pide al hacer checkout:

```
SOLICITADO ──aceptar──► ASIGNADO ──► EN_CAMINO ──► EN_TRASLADO ──QR──► FINALIZADO
    └────────cancelar────────┘   (CANCELADO solo antes de que el taxista salga)
```

| Estado | Quién lo produce |
|---|---|
| `SOLICITADO` | La app móvil al pedir el taxi (`POST /viajes`) |
| `ASIGNADO` | Un taxista acepta el pedido (`POST /viajes/{id}/aceptar`) |
| `EN_CAMINO` / `EN_TRASLADO` | El taxista asignado (`PATCH /viajes/{id}/estado`) |
| `FINALIZADO` | El taxista escanea el QR del cliente (`POST /viajes/{id}/finalizar`) |
| `CANCELADO` | La app móvil, solo en `SOLICITADO` o `ASIGNADO` (`POST /viajes/{id}/cancelar`) |

> Por ahora el taxista se identifica enviando su `taxistaId` en el body; cuando haya autenticación saldrá del token.

### Formato `ViajeResponse`

```json
{
  "id": 12,
  "codigoReserva": "HG-12345",
  "pasajero": "Harold Cueva",
  "hotelNombre": "Kuntur Wasi Boutique",
  "hotelDireccion": "Calle Palacio 123, Cusco",
  "origenLatitud": -13.5147,
  "origenLongitud": -71.9754,
  "aeropuerto": "Aeropuerto Internacional Alejandro Velasco Astete (CUZ)",
  "destinoLatitud": -13.5357,
  "destinoLongitud": -71.9388,
  "notas": "Llevo 2 maletas grandes",
  "estado": "EN_CAMINO",
  "conductor": { "id": 1, "nombres": "Carlos", "apellidos": "Quispe", "telefono": "+51987654321",
                 "fotoUrl": "...", "placaAuto": "V2C-452", "fotoAutoUrl": "...",
                 "estado": "HABILITADO", "valoracionPromedio": 4.5 },
  "ubicacion": { "latitud": -13.5201, "longitud": -71.9702, "actualizada": "2026-09-26T15:20:05" },
  "fechaSolicitud": "2026-09-26T15:10:00",
  "fechaAsignacion": "2026-09-26T15:11:30",
  "fechaFinalizacion": null
}
```

`conductor` y `ubicacion` son `null` hasta que se asigna un taxista y este reporta su posición. `codigoQr` **solo** aparece en la respuesta de `POST /viajes` (va al hotel, que lo envía al cliente); no se expone en ningún otro endpoint para que el taxista no pueda finalizar sin escanearlo.

---

## POST `/viajes`

La app móvil solicita el taxi. Queda en `SOLICITADO`.

```json
{
  "codigoReserva": "HG-12345",
  "pasajero": "Harold Cueva",
  "hotelNombre": "Kuntur Wasi Boutique",
  "hotelDireccion": "Calle Palacio 123, Cusco",
  "origenLatitud": -13.5147,
  "origenLongitud": -71.9754,
  "aeropuerto": "Aeropuerto Internacional Alejandro Velasco Astete (CUZ)",
  "destinoLatitud": -13.5357,
  "destinoLongitud": -71.9388,
  "notas": "Llevo 2 maletas grandes"
}
```

`destinoLatitud`, `destinoLongitud` y `notas` son opcionales.

También son opcionales, y el servidor los guarda y los devuelve para que el taxista los vea: `fechaHoraProgramada`
(ISO local, p. ej. `2026-11-23T04:11`), `cantidadPasajeros`, `cantidadNinos`, `cantidadMascotas` y `pasajeroFotoUrl`
(solo se guarda si es una URL `https`).

**Respuesta `201 Created`**: `ViajeResponse` **con** `"codigoQr": "TX-3Y6YPFZE"`.
**Errores**: `400` validación; `409` si esa reserva ya tiene un servicio abierto.

## GET `/viajes`

Listado. Filtros opcionales:
- `?estado=SOLICITADO` → pedidos que los taxistas pueden aceptar (los más antiguos primero).
- `?taxistaId=1` → servicios de un taxista (se combina con `estado`).
- `?hotelId=1` → servicios de un hotel aliado (se combina con `estado`; para `ADMIN_HOTEL` se filtra automáticamente por su propio `hotelId`).

## GET `/viajes/{id}`

Estado actual, taxista asignado y su última ubicación. Lo consulta la app del cliente periódicamente para el seguimiento en el mapa. **`404`** si no existe.

## POST `/viajes/{id}/aceptar`

```json
{ "taxistaId": 1 }
```

Pasa a `ASIGNADO`. La asignación es atómica: si dos taxistas aceptan a la vez, solo uno lo obtiene.
**Errores**: `403` si el taxista no está `HABILITADO`; `409` si el pedido ya no está `SOLICITADO` o si el taxista ya tiene otro servicio en curso.

## PATCH `/viajes/{id}/estado`

```json
{ "taxistaId": 1, "estado": "EN_CAMINO" }
```

Solo el taxista asignado, y solo al estado siguiente: `ASIGNADO → EN_CAMINO → EN_TRASLADO`.
**Errores**: `403` si no es su servicio; `409` si la transición no es válida (incluye intentar `FINALIZADO` por aquí).

## PUT `/viajes/{id}/ubicacion`

```json
{ "taxistaId": 1, "latitud": -13.5201, "longitud": -71.9702 }
```

El dispositivo del taxista la envía periódicamente mientras el servicio está `ASIGNADO`, `EN_CAMINO` o `EN_TRASLADO`.
**Errores**: `400` coordenadas fuera de rango; `403` si no es su servicio; `409` si el servicio no está activo.

## POST `/viajes/{id}/finalizar`

```json
{ "taxistaId": 1, "codigoQr": "TX-3Y6YPFZE" }
```

El taxista escanea el QR del cliente al llegar. Pasa a `FINALIZADO` si el servicio está `EN_TRASLADO` y el código coincide.
**Errores**: `403` si no es su servicio; `409` si no está `EN_TRASLADO` o el QR no corresponde.

## POST `/viajes/{id}/cancelar`

Sin body. Solo en `SOLICITADO` o `ASIGNADO`; **`409`** en cualquier otro estado.

---

## Permisos por rol en los viajes (Fases 1, 2 y 5)

| Operación | `CLIENTE` (huésped) | `TAXISTA` | `ADMIN_HOTEL` | `SUPERADMIN` / panel web |
|---|---|---|---|---|
| `POST /viajes` | Sí (queda a su nombre: `cliente_uid`) | Sí | Sí | Sí |
| `GET /viajes?estado=SOLICITADO` | Solo **sus** viajes `SOLICITADO` | Pedidos disponibles (exige `HABILITADO`; **403** si `PENDIENTE`/`DESHABILITADO`) | Solo los de **su hotel** | Todos |
| `GET /viajes` / `?taxistaId=` / `?hotelId=` | Solo **sus** viajes (ignora filtros ajenos) | Solo **sus** viajes (**403** si pide otro `taxistaId`) | Solo los de **su hotel** (**403** si pide otro `hotelId`) | Todos |
| `GET /viajes/{id}` | Solo el suyo (404 si es ajeno) | Solo el suyo, o `SOLICITADO` si está `HABILITADO` (**403** en otro caso) | Solo si pertenece a **su hotel** (**403** en otro caso) | Todos |
| `POST /viajes/{id}/cancelar` | Solo el suyo | **403** | Solo si pertenece a **su hotel** (**403** en otro caso) | Sí |
| `aceptar`, `estado`, `ubicacion`, `finalizar` | **403** | Solo el suyo y estando `HABILITADO` (**403** si no; el `taxistaId` sale del token) | **403** | Con `taxistaId` en el body |
| `POST /taxistas/{id}/calificaciones` | Solo a quien hizo **su** viaje `FINALIZADO`; `referenciaServicio` = `codigoReserva`; una vez por viaje (409 si repite) | **403** | Sí | Sí |

---

# Notificaciones push (Fase 3)

Exige un ID token de Firebase (el token FCM queda asociado al UID de quien llama).

## POST `/dispositivos`

```json
{ "fcmToken": "<token FCM del celular>", "plataforma": "ANDROID" }
```

Respuesta `200 {"registrado": true}`. Si el token ya existía pasa a la cuenta actual (un celular compartido recibe los avisos de quien inició sesión en último lugar). **`403`** si la sesión no es de Firebase.

## DELETE `/dispositivos?token=<token FCM>`

`204`. Solo borra los tokens de la propia cuenta. La app lo llama al cerrar sesión.

## Qué avisos se envían

El servidor envía el aviso **después de confirmar** el cambio del viaje (no bloquea ni revierte la operación si el envío falla). Son mensajes de datos de FCM: `data.title` y `data.body` ya vienen redactados, más `type`, `viajeId`, `codigoReserva` y `estado`.

| Evento | Destinatarios | `type` |
|---|---|---|
| Viaje solicitado | Todos los taxistas `HABILITADO` con dispositivo registrado | `NUEVO_VIAJE` |
| Taxista asignado | El huésped que lo pidió | `TAXI_ASIGNADO` |
| Taxista en camino | El huésped | `TAXI_EN_CAMINO` |
| En traslado | El huésped | `TAXI_EN_TRASLADO` |
| Finalizado | El huésped | `TAXI_FINALIZADO` |
| Cancelado | El taxista asignado (si lo había) | `TAXI_CANCELADO` |
| Expirado (nadie lo aceptó en 30 min) | El huésped | `TAXI_EXPIRADO` |

Los tokens que FCM marca como no registrados (app desinstalada) los devuelve la Lambda y Spring los borra.

---

# Fotos en S3 (Fase 4)

Las fotos de perfil y de vehículo del taxista ya no viajan en base64 dentro de la base: se suben directo a S3 y la API
guarda solo la URL (`fotoUrl`, `fotoAutoUrl`).

## POST `/fotos/presign`

Requiere un ID token de Firebase. Body: `{"tipo": "perfil" | "vehiculo", "contentType": "image/jpeg" | "image/png" | "image/webp"}`.
Respuesta `200`:

```json
{ "url": "https://<bucket>.s3.amazonaws.com/", "fields": { "key": "raw/<uid>/<id>.jpg", "...": "..." },
  "publicUrl": "https://<bucket>.s3.us-east-1.amazonaws.com/pub/<uid>/<id>.jpg",
  "thumbUrl": ".../pub/<uid>/<id>_thumb.jpg", "maxBytes": 5242880 }
```

Pasos del cliente: 1) pedir esta subida; 2) `POST` multipart a `url` con **todos** los `fields` y el archivo en un campo
`file` **al final**; 3) esperar unos segundos a que exista `publicUrl` (una Lambda valida y reduce la imagen); 4) enviar
`publicUrl` en `fotoUrl` / `fotoAutoUrl` al registrar o editar. La miniatura de 320 px está en `thumbUrl`
(mismo nombre con `_thumb`). Límite: 5 MB. **`503`** si el almacenamiento no está configurado (la web entonces usa base64).

## POST `/fotos/migrar`

Solo `SUPERADMIN`. Mueve a S3 las fotos que seguían en base64 en MySQL. Respuesta `{"migradas", "fallidas", "yaMigradas"}`;
se puede repetir sin riesgo.

## Valores aceptados en `fotoUrl` / `fotoAutoUrl`

URL del bucket (`pub/<uid>/<id>.jpg`) y, durante la transición, base64 (`data:image/...`, máx. ~3 MB) y URLs `https://`
externas. Todo lo demás responde **`400`**.

---

# Límites y protecciones (Fase 5)

- **Límite de uso por IP, por minuto:** `10` en inicios de sesión y registros (`/api/auth/login`, `/api/auth/login-admin`, `/api/auth/firebase`, `POST /api/taxistas`, `/processLogin`) y `300` en el resto de `/api/**`. Al pasarse responde **`429`** con la cabecera `Retry-After` (segundos). Una app que consulta cada 5 s usa ~12 por minuto.
- **Solo vía API Gateway:** con `ORIGIN_VERIFY_SECRET` definido, toda petición sin la cabecera `X-Origin-Verify` correcta recibe **`403`** `Acceso directo no permitido`. La cabecera la agrega el gateway; los clientes no la envían.
- **Servicios sin taxista:** un servicio `SOLICITADO` que nadie acepta en 30 minutos (`VIAJE_EXPIRA_MINUTOS`) pasa a `CANCELADO` y el huésped recibe el aviso `TAXI_EXPIRADO`; puede volver a solicitarlo.
- **Dispositivos:** los tokens de notificaciones que no se renuevan en 60 días se borran cada madrugada.

## Pendiente

- Subida real de fotos (hoy `fotoUrl`/`fotoAutoUrl` son campos de texto/URL o base64 — falta decidir dónde alojar archivos binarios en producción, ej. un bucket S3/Cloud Storage).

---

# Ida, vuelta y requisitos del viaje

`POST /viajes` acepta además: `sentido` (`HOTEL_AEROPUERTO` por defecto, o `AEROPUERTO_HOTEL`), `cantidadPasajeros`, `cantidadNinos`, `cantidadMascotas`, `requiereAccesible`, `fechaHoraProgramada` y `pasajeroFotoUrl`. En ambos sentidos `origenLatitud/Longitud` son las del hotel y `destinoLatitud/Longitud` las del aeropuerto. `ViajeResponse` devuelve esos campos.

Los taxistas declaran `capacidadPasajeros`, `aceptaNinos`, `aceptaMascotas` y `vehiculoAccesible`. Cada taxista solo lista los pedidos que su vehículo puede cubrir y `aceptar` responde `409` si no puede.

La calificación de un viaje de ida usa `referenciaServicio` = `codigoReserva` + `-IDA`.
