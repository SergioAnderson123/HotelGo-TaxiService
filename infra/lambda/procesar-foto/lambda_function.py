"""
Lambda "procesar-foto": fotos de perfil y de vehiculo de los taxistas en S3.

Hace dos trabajos con una sola funcion:

1) Por HTTP (Function URL), llamada por Spring con la cabecera  X-Fotos-Secret:
     {"accion": "presign", "uid": "...", "tipo": "perfil|vehiculo", "contentType": "image/jpeg"}
        -> {"url", "fields", "key", "publicUrl", "thumbUrl", "maxBytes"}   (POST prefirmado: el cliente sube directo a S3)
     {"accion": "subir", "uid": "...", "tipo": "...", "dataUrl": "data:image/jpeg;base64,..."}
        -> {"publicUrl", "thumbUrl"}   (procesa en el acto: sirve para migrar las fotos que estaban en base64 en MySQL)

2) Por evento de S3 (ObjectCreated en raw/): valida que sea realmente una imagen, corrige la rotacion, quita los
   metadatos (EXIF/GPS), la reduce y guarda  pub/<uid>/<id>.jpg  y  pub/<uid>/<id>_thumb.jpg ; luego borra el original.
   Si no es una imagen valida, solo borra el original.

Variables de entorno:  FOTOS_BUCKET, FOTOS_SECRET, FOTOS_REGION (def. us-east-1), FOTOS_PUBLIC_BASE (opcional;
por defecto https://<bucket>.s3.<region>.amazonaws.com).
"""
import base64
import hmac
import io
import json
import logging
import os
import re
import uuid
from urllib.parse import unquote_plus

LOG = logging.getLogger()
LOG.setLevel(logging.INFO)

MAX_BYTES = 5 * 1024 * 1024          # tamano maximo del original
MAX_PIXELES = 40_000_000             # contra "bombas de descompresion"
LADO_MAX = 1280                      # foto principal
LADO_MINIATURA = 320
CALIDAD = 85
FORMATOS = {"JPEG", "PNG", "WEBP"}
TIPOS_PERMITIDOS = {"image/jpeg": "jpg", "image/png": "png", "image/webp": "webp"}
UID_OK = re.compile(r"^[A-Za-z0-9_-]{1,128}$")
ID_OK = re.compile(r"^[0-9a-f]{32}$")

_s3 = None


def _cliente():
    global _s3
    if _s3 is None:
        import boto3
        _s3 = boto3.client("s3", region_name=os.environ.get("FOTOS_REGION", "us-east-1"))
    return _s3


def _bucket():
    return os.environ["FOTOS_BUCKET"]


def _base_publica():
    base = os.environ.get("FOTOS_PUBLIC_BASE")
    if base:
        return base.rstrip("/")
    return "https://%s.s3.%s.amazonaws.com" % (_bucket(), os.environ.get("FOTOS_REGION", "us-east-1"))


def _url_publica(uid, foto_id, miniatura=False):
    return "%s/pub/%s/%s%s.jpg" % (_base_publica(), uid, foto_id, "_thumb" if miniatura else "")


# ───────────────────────── Procesamiento de imagen ─────────────────────────

class ImagenInvalida(Exception):
    pass


def procesar_imagen(datos):
    """Devuelve (jpeg_principal, jpeg_miniatura). Lanza ImagenInvalida si no es una imagen aceptable."""
    from PIL import Image, ImageOps, UnidentifiedImageError

    if len(datos) > MAX_BYTES:
        raise ImagenInvalida("la imagen supera %d MB" % (MAX_BYTES // 1024 // 1024))
    Image.MAX_IMAGE_PIXELS = MAX_PIXELES
    try:
        with Image.open(io.BytesIO(datos)) as img:
            if img.format not in FORMATOS:
                raise ImagenInvalida("formato no permitido: %s" % img.format)
            img.load()                              # decodifica de verdad: detecta archivos truncados o falsos
            img = ImageOps.exif_transpose(img)      # respeta la orientacion del celular
            if img.mode in ("RGBA", "LA", "P"):
                fondo = Image.new("RGB", img.size, (255, 255, 255))
                rgba = img.convert("RGBA")
                fondo.paste(rgba, mask=rgba.split()[3])
                img = fondo
            else:
                img = img.convert("RGB")
            return _jpeg(img, LADO_MAX), _jpeg(img, LADO_MINIATURA)
    except ImagenInvalida:
        raise
    except (UnidentifiedImageError, OSError, ValueError, Image.DecompressionBombError) as e:
        raise ImagenInvalida("no es una imagen valida (%s)" % e.__class__.__name__)


def _jpeg(img, lado):
    from PIL import Image
    copia = img.copy()
    copia.thumbnail((lado, lado), Image.LANCZOS)    # solo reduce, nunca agranda
    salida = io.BytesIO()
    copia.save(salida, "JPEG", quality=CALIDAD, optimize=True)   # sin EXIF: no se pasa exif=
    return salida.getvalue()


def _guardar(s3, uid, foto_id, principal, miniatura):
    comunes = {"Bucket": _bucket(), "ContentType": "image/jpeg", "CacheControl": "public, max-age=31536000, immutable"}
    s3.put_object(Key="pub/%s/%s.jpg" % (uid, foto_id), Body=principal, **comunes)
    s3.put_object(Key="pub/%s/%s_thumb.jpg" % (uid, foto_id), Body=miniatura, **comunes)


# ───────────────────────── Evento de S3 ─────────────────────────

def procesar_evento_s3(event, s3=None):
    s3 = s3 or _cliente()
    resultados = []
    for r in event.get("Records", []):
        bucket = r["s3"]["bucket"]["name"]
        key = unquote_plus(r["s3"]["object"]["key"])
        partes = key.split("/")
        # raw/<uid>/<id>.<ext>
        if len(partes) != 3 or partes[0] != "raw" or not UID_OK.match(partes[1]):
            LOG.warning("Objeto ignorado (ruta inesperada): %s", key)
            continue
        uid = partes[1]
        foto_id = partes[2].rsplit(".", 1)[0]
        if not ID_OK.match(foto_id):
            LOG.warning("Objeto ignorado (id inesperado): %s", key)
            continue
        try:
            datos = s3.get_object(Bucket=bucket, Key=key)["Body"].read(MAX_BYTES + 1)
            principal, miniatura = procesar_imagen(datos)
            _guardar(s3, uid, foto_id, principal, miniatura)
            resultados.append({"key": key, "ok": True})
        except ImagenInvalida as e:
            LOG.warning("Imagen rechazada %s: %s", key, e)
            resultados.append({"key": key, "ok": False, "motivo": str(e)})
        finally:
            try:
                s3.delete_object(Bucket=bucket, Key=key)   # el original nunca se conserva
            except Exception:
                LOG.exception("No se pudo borrar el original %s", key)
    return {"procesados": resultados}


# ───────────────────────── HTTP (Function URL) ─────────────────────────

def _respuesta(codigo, cuerpo):
    return {"statusCode": codigo, "headers": {"Content-Type": "application/json"}, "body": json.dumps(cuerpo)}


def _presign(uid, tipo, content_type, s3):
    if content_type not in TIPOS_PERMITIDOS:
        raise ValueError("contentType no permitido (usa image/jpeg, image/png o image/webp)")
    foto_id = uuid.uuid4().hex
    key = "raw/%s/%s.%s" % (uid, foto_id, TIPOS_PERMITIDOS[content_type])
    post = s3.generate_presigned_post(
        Bucket=_bucket(), Key=key,
        Fields={"Content-Type": content_type},
        Conditions=[["content-length-range", 1, MAX_BYTES], ["eq", "$Content-Type", content_type]],
        ExpiresIn=300,
    )
    return {"url": post["url"], "fields": post["fields"], "key": key, "maxBytes": MAX_BYTES,
            "publicUrl": _url_publica(uid, foto_id), "thumbUrl": _url_publica(uid, foto_id, True)}


def _subir(uid, data_url, s3):
    m = re.match(r"^data:(image/[a-z0-9.+-]+);base64,(.+)$", data_url or "", re.DOTALL)
    if not m:
        raise ValueError("dataUrl invalido")
    try:
        datos = base64.b64decode(m.group(2), validate=False)
    except Exception:
        raise ValueError("base64 invalido")
    principal, miniatura = procesar_imagen(datos)
    foto_id = uuid.uuid4().hex
    _guardar(s3, uid, foto_id, principal, miniatura)
    return {"publicUrl": _url_publica(uid, foto_id), "thumbUrl": _url_publica(uid, foto_id, True)}


def lambda_handler(event, context=None, s3=None):
    if "Records" in event:                      # disparado por S3
        return procesar_evento_s3(event, s3)

    esperado = os.environ.get("FOTOS_SECRET", "")
    headers = {str(k).lower(): v for k, v in (event.get("headers") or {}).items()}
    recibido = headers.get("x-fotos-secret", "")
    if not esperado or not hmac.compare_digest(recibido.encode("utf-8"), esperado.encode("utf-8")):
        return _respuesta(401, {"error": "unauthorized"})

    try:
        body = event.get("body") or "{}"
        if event.get("isBase64Encoded"):
            body = base64.b64decode(body).decode("utf-8")
        p = json.loads(body)
        uid = str(p.get("uid", ""))
        if not UID_OK.match(uid):
            raise ValueError("uid invalido")
        accion = p.get("accion")
        s3 = s3 or _cliente()
        if accion == "presign":
            tipo = p.get("tipo")
            if tipo not in ("perfil", "vehiculo"):
                raise ValueError("tipo debe ser perfil o vehiculo")
            return _respuesta(200, _presign(uid, tipo, p.get("contentType"), s3))
        if accion == "subir":
            return _respuesta(200, _subir(uid, p.get("dataUrl"), s3))
        raise ValueError("accion desconocida")
    except ImagenInvalida as e:
        return _respuesta(422, {"error": "imagen_invalida", "detail": str(e)})
    except (ValueError, TypeError) as e:
        return _respuesta(400, {"error": "bad_request", "detail": str(e)})
    except Exception as e:
        LOG.exception("Fallo inesperado")
        return _respuesta(502, {"error": "s3_unavailable", "detail": str(e)[:200]})
