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

Lista los taxistas en estado `HABILITADO` — lo consume la app móvil para saber qué taxistas puede ofrecer.

**Respuesta `200 OK`**: arreglo de objetos con el mismo formato de `TaxistaResponse`.

---

## PATCH `/taxistas/{id}/estado`

El Superadmin habilita o deshabilita a un taxista (desde la app móvil, sección de gestión de usuarios).

**Request body**

```json
{ "estado": "HABILITADO" }
```

Valores válidos: `PENDIENTE`, `HABILITADO`, `DESHABILITADO`.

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

## Pendiente (fuera del alcance de este primer entregable)

- Autenticación/autorización de los endpoints (por ahora abiertos — falta definir si se protege con JWT o similar antes de producción).
- Endpoints de estado y ubicación del servicio de taxi en curso (`SOLICITADO`/`ASIGNADO`/`EN CAMINO`/`EN TRASLADO`/`FINALIZADO`) — se agregarán cuando se implemente el flujo completo de solicitud de taxi entre ambos sistemas.
- Subida real de fotos (hoy `fotoUrl`/`fotoAutoUrl` son solo campos de texto — falta decidir dónde se van a alojar las imágenes, ej. un bucket S3/Cloud Storage).
