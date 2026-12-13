# Flujo de los taxistas y de la API REST para la app móvil

Responde a dos preguntas de la web de gestión de taxistas:

1. **¿Cómo es el flujo de un taxista y dónde se guardan sus datos?**
2. **¿Cómo, mediante la API REST, la app móvil principal consulta taxistas disponibles, obtiene los datos del taxista
   asignado, conoce el estado del servicio y consulta su ubicación?**

Contrato completo de endpoints: [`API.md`](../API.md).

---

## 1. Flujo de un taxista y dónde se guarda cada cosa

### 1.1 Ciclo de vida

```
 Registro web            Superadmin evalúa              Uso diario
 /registro-taxista  ──►  /aprobaciones          ──►     App móvil (rol taxista)
 estado PENDIENTE        HABILITADO / DESHABILITADO      acepta y realiza servicios
        │                        │
        │ correo "recibimos      │ correo "cuenta aprobada" (HABILITADO)
        │ tu solicitud"          │ o "cuenta deshabilitada" (DESHABILITADO)
```

1. **Registro** (`/registro-taxista`): el taxista llena sus datos, elige sus dos fotos y una contraseña. El navegador valida
   todos los campos (`static/js/validaciones.js`); el servidor vuelve a validarlos (`ValidadorTaxista` + anotaciones de los DTO).
   El navegador crea su cuenta en **Firebase Authentication** y manda el expediente a `POST /api/taxistas`.
   Queda en **`PENDIENTE`** y recibe un correo de "solicitud recibida".
2. **Evaluación** (superadmin → `/aprobaciones`): ve el expediente (sin el UID de Firebase, que es un dato técnico) y lo
   **aprueba** (`HABILITADO`) o **rechaza** (`DESHABILITADO`) con `PATCH /api/taxistas/{id}/estado`. El taxista recibe el
   correo correspondiente.
3. **Operación**: ya `HABILITADO`, el taxista entra en la app con su cuenta de Firebase y la app llama a
   `POST /api/auth/firebase`, que le confirma `habilitado: true`. Solo un taxista `HABILITADO` puede ver pedidos, aceptarlos,
   reportar ubicación y finalizar servicios (el servidor responde `403` en cualquier otro estado).
4. **Deshabilitar** (superadmin → `/conductores` o `/consulta-conductor`): pasa a `DESHABILITADO`. Además de dejar de recibir
   servicios, **su cuenta de acceso (`usuarios.activo`) se desactiva**: ya no puede iniciar sesión en el portal web. Volver a
   habilitarlo reactiva la cuenta.
5. **Consulta y actualización** (superadmin → `/consulta-conductor`): busca al conductor por nombre, documento, placa, correo o
   teléfono; ve su información, cambia su estado, edita sus datos (validados) y ve sus servicios recientes. El propio
   taxista puede editar su perfil en `/perfil-taxista`.

### 1.2 Dónde se guarda

| Dato | Dónde | Detalle |
|---|---|---|
| Correo y **contraseña de acceso** | **Firebase Authentication** (proyecto `hotelgo-89e15`) | La contraseña real vive aquí; es la que usa la app móvil. El UID de Firebase se guarda como `taxistas.firebase_uid` para enlazar ambos mundos. |
| Perfil completo, vehículo y **estado** | **MySQL (RDS) → tabla `taxistas`** | Nombres, documento, fecha de nacimiento, teléfono, domicilio, placa, marca/modelo/color, `estado` (`PENDIENTE`/`HABILITADO`/`DESHABILITADO`), `firebase_uid`, hash BCrypt de la contraseña (para el acceso web). |
| Cuenta de acceso al portal web | **MySQL → tabla `usuarios`** | Una fila por taxista con `rol = TAXISTA`, `taxista_id` y `activo`. Se crea al registrarse; `activo` pasa a `false` al deshabilitarlo. |
| Calificaciones | MySQL → `calificaciones` | Las deja el huésped al finalizar un servicio. |
| Fotos (rostro y vehículo) | **S3** (`pub/<uid>/…`) cuando está configurado; si no, base64 en `taxistas.foto_url` / `foto_auto_url` | La web ya no pide URLs: la foto se sube en el registro. |
| Réplica del estado | Firebase Realtime Database `taxistas/{uid}` | Solo si `FIREBASE_DATABASE_URL` está definida (hoy no lo está en la nube); es opcional y no bloquea nada. |

**Administradores de hotel:** el superadmin los crea en `/administradores` con una **contraseña temporal** (la escribe o la
genera). Se guarda con BCrypt en `usuarios` (`rol = ADMIN_HOTEL`, `debe_cambiar_password = true`), el administrador recibe un
correo de bienvenida con esa contraseña y el sistema le obliga a cambiarla en su primer ingreso (`/cambiar-password`).

> Para que los correos salgan de verdad hay que definir `MAIL_USERNAME` y `MAIL_PASSWORD` (contraseña de aplicación de Gmail)
> en `/etc/hotelgo.env`. Sin ellos la web lo avisa al crear el administrador y la clave temporal se entrega por otro medio.

---

## 2. La app móvil y la API REST

La app **nunca toca la base de datos**: solo habla con la API (`https://<api-gateway>/api/...`). Todas las llamadas llevan
`Authorization: Bearer <ID token de Firebase>` (en Android: `FirebaseUser.getIdToken(false)`); el servidor lo valida contra
Google y decide el rol (huésped = `CLIENTE`, taxista = `TAXISTA`, …).

### 2.1 Resumen

| Lo que necesita la app | Endpoint | Quién lo usa |
|---|---|---|
| **Consultar taxistas disponibles** | `GET /api/taxistas/disponibles` | Cualquier usuario autenticado |
| **Datos del taxista asignado** | `GET /api/viajes/{id}` → campo `conductor` | El huésped dueño del servicio |
| **Estado del servicio** | `GET /api/viajes/{id}` → campo `estado` | El huésped (consulta cada ~5 s) |
| **Ubicación del taxista** | `GET /api/viajes/{id}` → campo `ubicacion` | El huésped (misma consulta) |
| Reportar su ubicación | `PUT /api/viajes/{id}/ubicacion` | El taxista asignado, cada pocos segundos |
| Estado de aprobación del taxista | `POST /api/auth/firebase` | La app del taxista al iniciar sesión |

### 2.2 Paso a paso

**A. El taxista inicia sesión (app del taxista)**
1. Firebase Authentication valida correo y contraseña → la app obtiene el ID token.
2. `POST /api/auth/firebase` con ese token → responde `{ habilitado, estado, perfil, token, … }`.
   Si `habilitado = false` la app muestra "pendiente / deshabilitado" y no ofrece pedidos.

**B. El huésped pide el taxi y ve quién está disponible**
1. `GET /api/taxistas/disponibles` → lista de taxistas `HABILITADO` **sin un servicio en curso** (`ASIGNADO`, `EN_CAMINO`
   o `EN_TRASLADO`). Es informativo: la asignación real la hace el taxista al aceptar.
2. `POST /api/viajes` → crea el servicio en estado `SOLICITADO` y responde con su `id` (y el `codigoQr` que va al hotel).
   El servidor avisa por push a todos los taxistas habilitados (`NUEVO_VIAJE`).

**C. Un taxista acepta → el huésped obtiene los datos del taxista asignado**
1. El taxista llama `POST /api/viajes/{id}/aceptar`. La asignación es atómica (si dos aceptan a la vez, gana uno) y el
   servicio pasa a `ASIGNADO`. El huésped recibe el push `TAXI_ASIGNADO`.
2. La app del huésped consulta `GET /api/viajes/{id}`. En `conductor` llegan los datos del taxista: nombres, apellidos,
   teléfono, foto, placa, marca/modelo/color, foto del auto, calificación promedio.

```json
{
  "id": 12, "codigoReserva": "HG-12345", "estado": "EN_CAMINO",
  "conductor": { "id": 1, "nombres": "Carlos", "apellidos": "Quispe", "telefono": "+51987654321",
                 "placaAuto": "V2C-452", "marcaAuto": "Toyota", "modeloAuto": "Corolla",
                 "colorAuto": "Blanco", "fotoUrl": "https://…", "valoracionPromedio": 4.5 },
  "ubicacion": { "latitud": -13.5201, "longitud": -71.9702, "actualizada": "2026-11-17T15:20:05-05:00" }
}
```

**D. Estado del servicio y ubicación en tiempo casi real**
- El taxista avanza el servicio con `PATCH /api/viajes/{id}/estado` (`EN_CAMINO` → `EN_TRASLADO`) y lo cierra con
  `POST /api/viajes/{id}/finalizar` escaneando el QR del huésped.
- Mientras tanto la app del taxista manda su GPS con `PUT /api/viajes/{id}/ubicacion` `{latitud, longitud}`.
- La app del huésped **repite `GET /api/viajes/{id}` cada ~5 segundos** y lee `estado` y `ubicacion` para dibujar el auto en
  el mapa. `ubicacion` es `null` hasta que el taxista reporta su primera posición. Los cambios de estado además llegan por push
  (`TAXI_EN_CAMINO`, `TAXI_EN_TRASLADO`, `TAXI_FINALIZADO`, …).

```
Huésped (app)                    API REST                     Taxista (app)
     │  POST /viajes ───────────────►  SOLICITADO
     │                                   │  push NUEVO_VIAJE ───────►│
     │                                   │◄── POST /viajes/{id}/aceptar
     │◄── push TAXI_ASIGNADO             ASIGNADO
     │  GET /viajes/{id} (cada 5 s) ─►  { estado, conductor, ubicacion }
     │                                   │◄── PUT /viajes/{id}/ubicacion (GPS)
     │                                   │◄── PATCH /viajes/{id}/estado → EN_CAMINO / EN_TRASLADO
     │                                   │◄── POST /viajes/{id}/finalizar (QR)
     │◄── push TAXI_FINALIZADO           FINALIZADO
     │  POST /taxistas/{id}/calificaciones (1-5)
```

### 2.3 Reglas de seguridad que aplica el servidor

- Un **huésped** solo ve **sus** servicios; un **taxista** solo los suyos o los `SOLICITADO` si está `HABILITADO`; un
  **administrador de hotel** solo los de su hotel; el **superadmin** todos.
- Aceptar, cambiar estado, reportar ubicación y finalizar exigen ser el taxista **asignado** y estar `HABILITADO`.
- Un taxista `DESHABILITADO` o `PENDIENTE` recibe `403` en todo lo anterior.
- Límite de uso por IP (`429`) y, si se activa, solo acceso a través del API Gateway (`X-Origin-Verify`).

### 2.4 Observación de privacidad (no se cambió, queda como recomendación)

`conductor` (y `GET /api/taxistas/{id}`) devuelven el mismo objeto que usa el panel del superadmin, que incluye
**documento, fecha de nacimiento, domicilio, correo y `firebaseUid`**. Para la app del huésped bastaría con nombres, teléfono,
fotos, vehículo y calificación. Recortar esos campos para los roles que no son superadmin es un cambio pequeño en el servidor,
pero hay que confirmar antes que la app Android no los lea como obligatorios.
