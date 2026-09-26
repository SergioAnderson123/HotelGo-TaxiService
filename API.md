# API REST — Sistema de Gestión de Taxistas

Base URL (local): `http://localhost:8080/api`

Todas las respuestas son JSON. Las fechas van en formato ISO-8601 (`YYYY-MM-DD` para fechas, `YYYY-MM-DDTHH:mm:ss` para fecha-hora).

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

**Errores**: `400` si el correo o el número de documento ya están registrados, o si falta un campo requerido.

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

**Respuesta `201 Created`**: `ViajeResponse` **con** `"codigoQr": "TX-3Y6YPFZE"`.
**Errores**: `400` validación; `409` si esa reserva ya tiene un servicio abierto.

## GET `/viajes`

Listado. Filtros opcionales:
- `?estado=SOLICITADO` → pedidos que los taxistas pueden aceptar (los más antiguos primero).
- `?taxistaId=1` → servicios de un taxista (se combina con `estado`).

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

## Pendiente

- Autenticación/autorización de los endpoints (por ahora abiertos — falta definir si se protege con JWT o similar antes de producción).
- Subida real de fotos (hoy `fotoUrl`/`fotoAutoUrl` son solo campos de texto — falta decidir dónde se van a alojar las imágenes, ej. un bucket S3/Cloud Storage).
