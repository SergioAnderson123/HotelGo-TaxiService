"""
Lambda "notificar-fcm": relay de notificaciones push de HotelGo hacia Firebase Cloud Messaging (FCM HTTP v1).

Por que existe: Firebase Cloud Functions exige el plan Blaze y el proyecto esta en Spark. Esta Lambda es la unica
pieza que guarda la credencial de Firebase; la EC2 (Spring) solo conoce la URL de la Lambda y un secreto compartido.

Entrada (POST, JSON), enviada por Spring con la cabecera  X-Push-Secret:
    {"tokens": ["..."], "title": "...", "body": "...", "data": {"type": "NUEVO_VIAJE", ...}}
Salida:
    {"sent": N, "failed": M, "invalidTokens": ["..."]}   <- tokens que FCM rechazo (Spring los borra de la base)

Se envia como mensaje de DATOS (no "notification"): la app decide como mostrarlo (canal, pantalla de destino).
El titulo y el cuerpo viajan en data.title y data.body.

Variables de entorno:
    PUSH_SECRET              secreto compartido con Spring (obligatorio)
    FCM_SERVICE_ACCOUNT      JSON de la cuenta de servicio de Firebase (pegado en la consola de Lambda), o bien el
                             JSON de configuracion de Workload Identity Federation ("type": "external_account"),
                             que NO es secreto y evita crear claves (hay organizaciones que las prohiben), o bien
    FCM_SERVICE_ACCOUNT_PARAM  nombre de un parametro SecureString de SSM Parameter Store que contiene ese JSON
"""
import base64
import hmac
import json
import logging
import os
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor

LOG = logging.getLogger()
LOG.setLevel(logging.INFO)

SCOPE = "https://www.googleapis.com/auth/firebase.messaging"
MAX_TOKENS = 500
FCM_URL = "https://fcm.googleapis.com/v1/projects/{project}/messages:send"

# Se reutilizan mientras el contenedor de Lambda siga caliente
_cache = {"account": None, "credentials": None}


# ───────────────────────── Credencial de Firebase ─────────────────────────

def _service_account():
    if _cache["account"] is None:
        raw = os.environ.get("FCM_SERVICE_ACCOUNT")
        param = os.environ.get("FCM_SERVICE_ACCOUNT_PARAM")
        if not raw and param:
            import boto3  # incluido en el runtime de Lambda
            raw = boto3.client("ssm").get_parameter(Name=param, WithDecryption=True)["Parameter"]["Value"]
        if not raw:
            raise RuntimeError("Falta FCM_SERVICE_ACCOUNT o FCM_SERVICE_ACCOUNT_PARAM")
        _cache["account"] = json.loads(raw)
    return _cache["account"]


def _access_token():
    """Token OAuth2 de corta vida para FCM, renovado automaticamente cuando vence."""
    import google.auth
    import google.auth.transport.requests
    from google.oauth2 import service_account

    if _cache["credentials"] is None:
        cuenta = _service_account()
        if cuenta.get("type") == "external_account":
            # Sin clave: la Lambda canjea sus credenciales de AWS (LabRole) por un token de Google
            # (Workload Identity Federation) y actua como la cuenta de servicio de Firebase
            import google.auth.aws
            _cache["credentials"] = google.auth.aws.Credentials.from_info(cuenta, scopes=[SCOPE])
        else:
            _cache["credentials"] = service_account.Credentials.from_service_account_info(cuenta, scopes=[SCOPE])
    creds = _cache["credentials"]
    if not creds.valid:
        creds.refresh(google.auth.transport.requests.Request())
    return creds.token


# ───────────────────────── Envio a FCM ─────────────────────────

def _post_fcm(project, token_oauth, mensaje):
    """Devuelve (status_http, cuerpo_json). Aislado para poder simularlo en las pruebas."""
    req = urllib.request.Request(
        FCM_URL.format(project=project),
        data=json.dumps({"message": mensaje}).encode("utf-8"),
        headers={"Authorization": "Bearer " + token_oauth, "Content-Type": "application/json; charset=UTF-8"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8") or "{}")
    except urllib.error.HTTPError as e:
        try:
            cuerpo = json.loads(e.read().decode("utf-8") or "{}")
        except ValueError:
            cuerpo = {}
        return e.code, cuerpo


def _es_token_invalido(status, cuerpo):
    """FCM responde 404 UNREGISTERED (app desinstalada) o 400 INVALID_ARGUMENT sobre el token."""
    if status not in (400, 404):
        return False
    error = (cuerpo or {}).get("error", {})
    if error.get("status") == "NOT_FOUND":
        return True
    for d in error.get("details", []):
        if d.get("errorCode") in ("UNREGISTERED", "INVALID_ARGUMENT"):
            return True
    return status == 404


def _construir_mensaje(token, titulo, cuerpo, datos):
    data = {str(k): str(v) for k, v in (datos or {}).items()}
    data["title"] = titulo
    data["body"] = cuerpo
    return {
        "token": token,
        "data": data,
        "android": {"priority": "HIGH", "ttl": "120s"},
    }


def enviar(tokens, titulo, cuerpo, datos, post=_post_fcm, access_token=None):
    """Envia a todos los tokens en paralelo y agrupa el resultado."""
    cuenta = _service_account()
    # La configuracion de federacion no trae project_id: se toma de FCM_PROJECT_ID
    project = cuenta.get("project_id") or os.environ.get("FCM_PROJECT_ID") or "hotelgo-89e15"
    oauth = access_token or _access_token()

    def uno(token):
        status, resp = post(project, oauth, _construir_mensaje(token, titulo, cuerpo, datos))
        return token, status, resp

    enviados, fallidos, invalidos = 0, 0, []
    with ThreadPoolExecutor(max_workers=min(10, max(1, len(tokens)))) as pool:
        for token, status, resp in pool.map(uno, tokens):
            if 200 <= status < 300:
                enviados += 1
            else:
                fallidos += 1
                if _es_token_invalido(status, resp):
                    invalidos.append(token)
                else:
                    LOG.warning("FCM rechazo un envio: HTTP %s %s", status, json.dumps(resp)[:300])
    return {"sent": enviados, "failed": fallidos, "invalidTokens": invalidos}


# ───────────────────────── Handler (Function URL) ─────────────────────────

def _respuesta(codigo, cuerpo):
    return {
        "statusCode": codigo,
        "headers": {"Content-Type": "application/json"},
        "body": json.dumps(cuerpo),
    }


def lambda_handler(event, context=None, post=_post_fcm, access_token=None):
    esperado = os.environ.get("PUSH_SECRET", "")
    headers = {str(k).lower(): v for k, v in (event.get("headers") or {}).items()}
    recibido = headers.get("x-push-secret", "")
    if not esperado or not hmac.compare_digest(recibido.encode("utf-8"), esperado.encode("utf-8")):
        return _respuesta(401, {"error": "unauthorized"})

    try:
        body = event.get("body") or "{}"
        if event.get("isBase64Encoded"):
            body = base64.b64decode(body).decode("utf-8")
        payload = json.loads(body)
        tokens = [t for t in payload.get("tokens", []) if isinstance(t, str) and t]
        titulo = str(payload.get("title", "")).strip()
        cuerpo = str(payload.get("body", "")).strip()
        datos = payload.get("data") or {}
        if not isinstance(datos, dict):
            raise ValueError("data debe ser un objeto")
    except (ValueError, TypeError) as e:
        return _respuesta(400, {"error": "bad_request", "detail": str(e)})

    if not tokens or not titulo:
        return _respuesta(400, {"error": "bad_request", "detail": "se requieren tokens y title"})
    if len(tokens) > MAX_TOKENS:
        return _respuesta(400, {"error": "bad_request", "detail": "maximo %d tokens por llamada" % MAX_TOKENS})

    try:
        return _respuesta(200, enviar(tokens, titulo, cuerpo, datos, post=post, access_token=access_token))
    except Exception as e:  # credencial ausente o FCM caido: Spring lo registra y sigue
        LOG.exception("Fallo al enviar las notificaciones")
        return _respuesta(502, {"error": "fcm_unavailable", "detail": str(e)[:200]})
