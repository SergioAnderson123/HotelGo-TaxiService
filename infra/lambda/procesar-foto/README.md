# Lambda `procesar-foto`

Fotos de los taxistas (perfil y vehículo) en S3, sin pasar los archivos por la EC2:

```
navegador ──(1) POST /api/fotos/presign ──► Spring ──► Lambda ──► subida firmada
navegador ──(2) POST archivo ─────────────────────────────────► S3  raw/<uid>/<id>.jpg
S3 ──(3) evento ObjectCreated ──► Lambda: valida, corrige rotación, quita EXIF, reduce
                                  └► S3  pub/<uid>/<id>.jpg (1280 px)  y  pub/<uid>/<id>_thumb.jpg (320 px); borra raw/
navegador/app ──(4) GET https://<bucket>.s3.<región>.amazonaws.com/pub/<uid>/<id>.jpg
```

La EC2 no tiene credenciales de AWS, por eso la **Lambda** es quien firma las subidas. La misma función atiende dos cosas:
las llamadas de Spring por HTTPS (cabecera `X-Fotos-Secret`) y los eventos de S3.

- **Límites de la subida (los impone S3, firmados):** máximo 5 MB y solo `image/jpeg`, `image/png` o `image/webp`.
- **Qué se publica:** siempre un JPEG nuevo, sin metadatos (se pierden EXIF y GPS). Si el archivo no es una imagen real
  (un PDF renombrado, HTML, archivo truncado, "bomba" de píxeles) no se publica y el original se borra.
- **Qué hay en `pub/`:** solo versiones procesadas. Los originales de `raw/` nunca se leen desde fuera.

## Probar el código (sin AWS)

```bash
pip install pillow
python -m unittest test_lambda_function.py
```

## Empaquetar

```bash
python build.py        # genera dist/procesar-foto.zip (~7 MB, Pillow para Linux x86_64 / Python 3.12)
```

## Crear todo en AWS (Learner Lab)

1. **Bucket S3** `hotelgo-fotos-058264519009` (región `us-east-1`, ACL desactivadas). Para que las fotos se vean en la web
   y la app hay que dejar leer **solo** `pub/*`:
   - Permisos → *Bloquear todo el acceso público* → editar y desmarcar **las dos opciones de "políticas de bucket"**
     (puedes dejar marcadas las de ACL).
   - Política del bucket:
     ```json
     {"Version":"2012-10-17","Statement":[{"Sid":"LecturaPublicaDeFotos","Effect":"Allow","Principal":"*",
       "Action":"s3:GetObject","Resource":"arn:aws:s3:::hotelgo-fotos-058264519009/pub/*"}]}
     ```
   - CORS (el navegador sube con POST desde la web):
     ```json
     [{"AllowedOrigins":["https://amqhepkll7.execute-api.us-east-1.amazonaws.com","http://localhost:8080"],
       "AllowedMethods":["POST"],"AllowedHeaders":["*"],"MaxAgeSeconds":3000}]
     ```
   - (Opcional) Regla de ciclo de vida: borrar objetos de `raw/` a los 1 día (por si una subida nunca se procesa).
2. **Función Lambda** `procesar-foto`: Python 3.12, x86_64, rol existente `LabRole`, **512 MB**, 30 s, código de
   `dist/procesar-foto.zip` (handler `lambda_function.lambda_handler`).
3. **Variables de entorno:** `FOTOS_BUCKET=hotelgo-fotos-058264519009`, `FOTOS_REGION=us-east-1`,
   `FOTOS_SECRET=<secreto largo, openssl rand -hex 32>`.
4. **URL de la función** (autenticación NONE; la protege la cabecera secreta).
5. **Desencadenador S3:** bucket `hotelgo-fotos-058264519009`, evento *All object create events*, prefijo `raw/`.
6. **EC2** (`/etc/hotelgo.env`), y reiniciar el servicio:
   ```
   FOTOS_RELAY_URL=<URL de la función>
   FOTOS_RELAY_SECRET=<el mismo valor que FOTOS_SECRET>
   FOTOS_BASE_URL=https://hotelgo-fotos-058264519009.s3.us-east-1.amazonaws.com
   ```
7. **Migrar las fotos que estaban en base64 en MySQL** (una vez, como superadmin): `POST /api/fotos/migrar`.
   Después, cuando todo esté migrado, poner `FOTOS_PERMITIR_BASE64=false`.

## Contrato (lo usa Spring)

| `accion` | Entrada | Respuesta |
|---|---|---|
| `presign` | `uid`, `tipo` (`perfil`/`vehiculo`), `contentType` | `200 {url, fields, key, publicUrl, thumbUrl, maxBytes}` |
| `subir` | `uid`, `tipo`, `dataUrl` (`data:image/...;base64,...`) | `200 {publicUrl, thumbUrl}` |

Errores: `401` secreto incorrecto, `400` datos inválidos, `422` la imagen no es válida, `502` S3 no responde.
