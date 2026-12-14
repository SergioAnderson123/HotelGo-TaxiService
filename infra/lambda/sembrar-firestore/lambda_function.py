"""
Lambda "sembrar-firestore": herramienta de mantenimiento para leer y escribir datos de Firestore (proyecto HotelGo) y
publicar el catalogo de imagenes en S3. NO tiene URL publica: solo se invoca desde la consola de Lambda (Probar) o
con credenciales de AWS. Se autentica ante Google con la misma federacion AWS -> Google que usa notificar-fcm
(Workload Identity Federation, sin claves), por eso puede escribir saltandose las reglas de seguridad de Firestore.

Acciones (campo "accion" del evento):
  {"accion": "listar", "coleccion": "hoteles"}                         -> documentos con sus campos
  {"accion": "parchear", "coleccion": "habitaciones", "id": "Hab. 101", "campos": {"hotelId": 1}}
  {"accion": "sembrar"}                                                  -> aplica seed.json (hoteles y habitaciones)
  {"accion": "imagenes"}                                                 -> sube imagenes/*.jpg a s3://<bucket>/pub/catalogo/
  {"accion": "lote", "operaciones": [{"c": "reservas", "id": "HG-X", "campos": {...}}, ...]}
                                                                         -> escribe/actualiza documentos en lotes de 400 (batchWrite)
  {"accion": "limpiar", "colecciones": ["reservas", ...], "semilla": "demo-v2"}
                                                                         -> borra solo los documentos marcados con esa semilla

Variables de entorno: FCM_SERVICE_ACCOUNT (JSON de la federacion, el mismo de notificar-fcm), FOTOS_BUCKET, FOTOS_REGION.
"""
import json
import logging
import os
import urllib.parse
import urllib.request
import urllib.error

LOG = logging.getLogger()
LOG.setLevel(logging.INFO)

PROYECTO = "hotelgo-89e15"
BASE = "https://firestore.googleapis.com/v1/projects/%s/databases/(default)/documents" % PROYECTO
SCOPE = "https://www.googleapis.com/auth/datastore"
AQUI = os.path.dirname(os.path.abspath(__file__))

_cache = {"credenciales": None}


# ───────────────────────── Conversion Python <-> valores de Firestore ─────────────────────────

def a_valor(v):
    if v is None:
        return {"nullValue": None}
    if isinstance(v, bool):
        return {"booleanValue": v}
    if isinstance(v, int):
        return {"integerValue": str(v)}
    if isinstance(v, float):
        return {"doubleValue": v}
    if isinstance(v, str):
        return {"stringValue": v}
    if isinstance(v, (list, tuple)):
        return {"arrayValue": {"values": [a_valor(x) for x in v]}}
    if isinstance(v, dict):
        return {"mapValue": {"fields": {k: a_valor(x) for k, x in v.items()}}}
    raise TypeError("tipo no soportado: %r" % type(v))


def de_valor(v):
    if "nullValue" in v:
        return None
    if "booleanValue" in v:
        return v["booleanValue"]
    if "integerValue" in v:
        return int(v["integerValue"])
    if "doubleValue" in v:
        return v["doubleValue"]
    if "stringValue" in v:
        return v["stringValue"]
    if "timestampValue" in v:
        return v["timestampValue"]
    if "arrayValue" in v:
        return [de_valor(x) for x in v["arrayValue"].get("values", [])]
    if "mapValue" in v:
        return {k: de_valor(x) for k, x in v["mapValue"].get("fields", {}).items()}
    return v


def de_documento(doc):
    return {"id": doc["name"].rsplit("/", 1)[-1], **{k: de_valor(x) for k, x in doc.get("fields", {}).items()}}


# ───────────────────────── Acceso a Firestore (REST) ─────────────────────────

def _token():
    import google.auth.transport.requests

    # Uso local: FIREBASE_SA_FILE apunta al JSON de una cuenta de servicio (Firebase > Configuracion > Cuentas de servicio).
    # Guardalo FUERA del repo. En AWS se usa la federacion AWS -> Google de abajo, sin claves.
    if os.environ.get("FIREBASE_USE_ADC"):
        # Credenciales de tu cuenta de Google (gcloud auth application-default login): sirven si la organizacion no deja crear claves
        import google.auth
        if _cache["credenciales"] is None:
            _cache["credenciales"], _ = google.auth.default(scopes=["https://www.googleapis.com/auth/cloud-platform", SCOPE])
        c = _cache["credenciales"]
        if not c.valid:
            c.refresh(google.auth.transport.requests.Request())
        return c.token

    ruta = os.environ.get("FIREBASE_SA_FILE")
    if ruta:
        from google.oauth2 import service_account
        if _cache["credenciales"] is None:
            _cache["credenciales"] = service_account.Credentials.from_service_account_file(ruta, scopes=[SCOPE])
        c = _cache["credenciales"]
        if not c.valid:
            c.refresh(google.auth.transport.requests.Request())
        return c.token

    import google.auth.aws

    if _cache["credenciales"] is None:
        cfg = json.loads(os.environ["FCM_SERVICE_ACCOUNT"])
        _cache["credenciales"] = google.auth.aws.Credentials.from_info(cfg, scopes=[SCOPE])
    c = _cache["credenciales"]
    if not c.valid:
        c.refresh(google.auth.transport.requests.Request())
    return c.token


def _cabecera_proyecto():
    return {"X-Goog-User-Project": PROYECTO} if os.environ.get("FIREBASE_USE_ADC") else {}


def _llamar(metodo, url, cuerpo=None, token=None):
    req = urllib.request.Request(
        url, method=metodo,
        data=json.dumps(cuerpo).encode("utf-8") if cuerpo is not None else None,
        headers={"Authorization": "Bearer " + (token or _token()), "Content-Type": "application/json", **_cabecera_proyecto()})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.loads(r.read().decode("utf-8") or "{}")
    except urllib.error.HTTPError as e:
        raise RuntimeError("Firestore %s %s -> HTTP %s: %s" % (metodo, url, e.code, e.read().decode("utf-8")[:300]))


def listar(coleccion):
    docs, token_pagina = [], None
    while True:
        url = "%s/%s?pageSize=300" % (BASE, urllib.parse.quote(coleccion))
        if token_pagina:
            url += "&pageToken=" + urllib.parse.quote(token_pagina)
        r = _llamar("GET", url)
        docs += [de_documento(d) for d in r.get("documents", [])]
        token_pagina = r.get("nextPageToken")
        if not token_pagina:
            return docs


def parchear(coleccion, doc_id, campos):
    """Crea el documento si no existe y cambia SOLO los campos indicados (el resto se conserva)."""
    mascara = "&".join("updateMask.fieldPaths=" + urllib.parse.quote(k, safe="") for k in campos)
    url = "%s/%s/%s?%s" % (BASE, urllib.parse.quote(coleccion), urllib.parse.quote(doc_id, safe=""), mascara)
    _llamar("PATCH", url, {"fields": {k: a_valor(v) for k, v in campos.items()}})


RAIZ = "projects/%s/databases/(default)/documents" % PROYECTO
TAM_LOTE = 400


def construir_escritura(op):
    """Operacion {"c","id","campos"} -> escritura de batchWrite que cambia SOLO esos campos."""
    nombre = "%s/%s/%s" % (RAIZ, op["c"], urllib.parse.quote(str(op["id"]), safe=""))
    return {"update": {"name": nombre, "fields": {k: a_valor(v) for k, v in op["campos"].items()}},
            "updateMask": {"fieldPaths": list(op["campos"].keys())}}


def _batch(escrituras):
    r = _llamar("POST", "https://firestore.googleapis.com/v1/%s:batchWrite" % RAIZ.rsplit("/documents", 1)[0], {"writes": escrituras})
    fallos = [s for s in r.get("status", []) if s.get("code")]
    return len(escrituras) - len(fallos), fallos[:3]


def lote(operaciones, enviar=_batch):
    """Aplica las operaciones en lotes. Devuelve cuantas se escribieron y los primeros errores (si hubo)."""
    ok, errores = 0, []
    for i in range(0, len(operaciones), TAM_LOTE):
        escritas, fallos = enviar([construir_escritura(o) for o in operaciones[i:i + TAM_LOTE]])
        ok += escritas
        errores += fallos
    return {"escritas": ok, "total": len(operaciones), "errores": errores[:5]}


def limpiar(colecciones, semilla, lista=listar, enviar=_batch):
    """Borra los documentos creados por la siembra (campo semilla == valor), sin tocar el resto."""
    borrados = {}
    for col in colecciones:
        ids = [d["id"] for d in lista(col) if d.get("semilla") == semilla]
        for i in range(0, len(ids), TAM_LOTE):
            enviar([{"delete": "%s/%s/%s" % (RAIZ, col, urllib.parse.quote(str(x), safe=""))} for x in ids[i:i + TAM_LOTE]])
        borrados[col] = len(ids)
    return borrados


# ───────────────────────── Siembra ─────────────────────────

def cargar_seed():
    with open(os.path.join(AQUI, "seed.json"), encoding="utf-8") as f:
        return json.load(f)


def sembrar(seed=None, parchar=parchear, lista=listar):
    seed = seed or cargar_seed()
    resumen = {"hotelesActualizados": 0, "habitacionesConHotelId": 0, "habitacionesNuevas": 0}

    # 1) Habitaciones que ya existian y no tienen hotelId: se asignan al hotel indicado
    asignar = seed.get("asignarHotelId")
    por_tipo = seed.get("imagenPorTipo", {})
    base = seed.get("baseImagenes", "")
    resumen["habitacionesConImagen"] = 0
    if asignar:
        for h in lista("habitaciones"):
            campos = {}
            if not h.get("hotelId"):
                campos["hotelId"] = asignar
                resumen["habitacionesConHotelId"] += 1
            if not h.get("imagen") and por_tipo:
                tipo = (h.get("tipo") or "").lower()
                clave = "suite" if "suite" in tipo else "simple" if ("simple" in tipo or "individual" in tipo) else "doble"
                if por_tipo.get(clave):
                    campos["imagen"] = por_tipo[clave]
                    campos["imagenUrl"] = base + por_tipo[clave] + ".jpg"
                    resumen["habitacionesConImagen"] += 1
            if campos:
                parchar("habitaciones", h["id"], campos)

    # 2) Hoteles (se completan/crean con los campos del seed; lo demas se conserva)
    for hotel in seed.get("hoteles", []):
        campos = dict(hotel)
        parchar("hoteles", str(campos["id"]), campos)
        resumen["hotelesActualizados"] += 1

    # 3) Habitaciones nuevas (id de documento = numero)
    for hab in seed.get("habitaciones", []):
        parchar("habitaciones", hab["numero"], hab)
        resumen["habitacionesNuevas"] += 1
    return resumen


# ───────────────────────── Imagenes en S3 ─────────────────────────

def subir_imagenes(s3=None, carpeta=None):
    s3 = s3 or _s3()
    carpeta = carpeta or os.path.join(AQUI, "imagenes")
    subidas = []
    for nombre in sorted(os.listdir(carpeta)):
        if not nombre.lower().endswith(".jpg"):
            continue
        with open(os.path.join(carpeta, nombre), "rb") as f:
            datos = f.read()
        clave = "pub/catalogo/" + nombre
        s3.put_object(Bucket=os.environ["FOTOS_BUCKET"], Key=clave, Body=datos, ContentType="image/jpeg",
                      CacheControl="public, max-age=31536000")
        subidas.append({"clave": clave, "kb": len(datos) // 1024})
    return subidas


def _s3():
    import boto3
    return boto3.client("s3", region_name=os.environ.get("FOTOS_REGION", "us-east-1"))


# ───────────────────────── Handler ─────────────────────────

def lambda_handler(event, context=None):
    accion = (event or {}).get("accion")
    if accion == "listar":
        return {"documentos": listar(event["coleccion"])}
    if accion == "parchear":
        parchear(event["coleccion"], event["id"], event["campos"])
        return {"ok": True}
    if accion == "sembrar":
        return sembrar()
    if accion == "imagenes":
        return {"subidas": subir_imagenes()}
    if accion == "lote":
        return lote(event["operaciones"])
    if accion == "limpiar":
        return {"borrados": limpiar(event["colecciones"], event.get("semilla", "demo-v2"))}
    raise ValueError("accion desconocida: %r" % accion)
