"""Pruebas sin red ni credenciales reales:  python -m unittest test_lambda_function.py"""
import base64
import json
import os
import unittest

import lambda_function as lf

CUENTA = {"project_id": "hotelgo-89e15", "client_email": "x@hotelgo-89e15.iam.gserviceaccount.com"}


def evento(payload, secreto="s3creto", base64_body=False):
    body = json.dumps(payload)
    if base64_body:
        body = base64.b64encode(body.encode()).decode()
    return {"headers": {"X-Push-Secret": secreto, "content-type": "application/json"},
            "body": body, "isBase64Encoded": base64_body}


class PruebasLambda(unittest.TestCase):
    def setUp(self):
        os.environ["PUSH_SECRET"] = "s3creto"
        lf._cache["account"] = CUENTA
        self.enviados = []

    def post_ok(self, project, oauth, mensaje):
        self.enviados.append((project, oauth, mensaje))
        return 200, {"name": "projects/x/messages/1"}

    def test_rechaza_sin_secreto_o_con_secreto_incorrecto(self):
        malo = lf.lambda_handler(evento({"tokens": ["a"], "title": "t"}, secreto="otro"), None, post=self.post_ok, access_token="x")
        self.assertEqual(401, malo["statusCode"])
        sin = lf.lambda_handler({"headers": {}, "body": "{}"}, None, post=self.post_ok, access_token="x")
        self.assertEqual(401, sin["statusCode"])
        self.assertEqual([], self.enviados)

    def test_rechaza_si_el_servidor_no_tiene_secreto_configurado(self):
        os.environ["PUSH_SECRET"] = ""
        r = lf.lambda_handler(evento({"tokens": ["a"], "title": "t"}, secreto=""), None, post=self.post_ok, access_token="x")
        self.assertEqual(401, r["statusCode"])

    def test_valida_el_cuerpo(self):
        for payload in ({"tokens": [], "title": "t"}, {"tokens": ["a"], "title": ""}, {"tokens": ["a"], "title": "t", "data": "no"}):
            r = lf.lambda_handler(evento(payload), None, post=self.post_ok, access_token="x")
            self.assertEqual(400, r["statusCode"], payload)
        r = lf.lambda_handler({"headers": {"x-push-secret": "s3creto"}, "body": "no es json"}, None, post=self.post_ok, access_token="x")
        self.assertEqual(400, r["statusCode"])
        r = lf.lambda_handler(evento({"tokens": ["t%d" % i for i in range(501)], "title": "t"}), None, post=self.post_ok, access_token="x")
        self.assertEqual(400, r["statusCode"])

    def test_envia_mensaje_de_datos_con_titulo_y_cuerpo(self):
        r = lf.lambda_handler(evento({"tokens": ["tok-1", "tok-2"], "title": "Nuevo servicio", "body": "Harold • Kuntur Wasi",
                                      "data": {"type": "NUEVO_VIAJE", "viajeId": 12}}),
                              None, post=self.post_ok, access_token="tok-oauth")
        self.assertEqual(200, r["statusCode"])
        self.assertEqual({"sent": 2, "failed": 0, "invalidTokens": []}, json.loads(r["body"]))
        self.assertEqual({"tok-1", "tok-2"}, {m["token"] for _, _, m in self.enviados})
        project, oauth, mensaje = self.enviados[0]
        self.assertEqual("hotelgo-89e15", project)
        self.assertEqual("tok-oauth", oauth)
        self.assertNotIn("notification", mensaje)  # mensaje de DATOS: la app decide como mostrarlo
        self.assertEqual("Nuevo servicio", mensaje["data"]["title"])
        self.assertEqual("Harold • Kuntur Wasi", mensaje["data"]["body"])
        self.assertEqual("NUEVO_VIAJE", mensaje["data"]["type"])
        self.assertEqual("12", mensaje["data"]["viajeId"])  # FCM exige valores string
        self.assertEqual("HIGH", mensaje["android"]["priority"])

    def test_acepta_cuerpo_en_base64(self):
        r = lf.lambda_handler(evento({"tokens": ["a"], "title": "t"}, base64_body=True), None, post=self.post_ok, access_token="x")
        self.assertEqual(200, r["statusCode"])

    def test_reporta_tokens_invalidos_sin_confundirlos_con_otros_errores(self):
        def post(project, oauth, mensaje):
            t = mensaje["token"]
            if t == "muerto":
                return 404, {"error": {"status": "NOT_FOUND", "details": [{"errorCode": "UNREGISTERED"}]}}
            if t == "mal-formado":
                return 400, {"error": {"status": "INVALID_ARGUMENT", "details": [{"errorCode": "INVALID_ARGUMENT"}]}}
            if t == "caido":
                return 503, {"error": {"status": "UNAVAILABLE"}}
            return 200, {}

        r = lf.lambda_handler(evento({"tokens": ["bueno", "muerto", "mal-formado", "caido"], "title": "t"}), None,
                              post=post, access_token="x")
        resultado = json.loads(r["body"])
        self.assertEqual(200, r["statusCode"])
        self.assertEqual(1, resultado["sent"])
        self.assertEqual(3, resultado["failed"])
        self.assertEqual({"muerto", "mal-formado"}, set(resultado["invalidTokens"]))  # el 503 es transitorio: NO se borra

    def test_federacion_sin_clave_usa_project_id_por_defecto_y_carga_credenciales_externas(self):
        lf._cache["account"] = {"type": "external_account", "audience": "//iam.googleapis.com/x",
                                "subject_token_type": "urn:ietf:params:aws:token-type:aws4_request"}
        lf._cache["credentials"] = None
        r = lf.lambda_handler(evento({"tokens": ["a"], "title": "t"}), None, post=self.post_ok, access_token="oauth")
        self.assertEqual(200, r["statusCode"])
        self.assertEqual("hotelgo-89e15", self.enviados[0][0])
        lf._cache["credentials"] = None

    def test_responde_502_si_falla_la_credencial(self):
        lf._cache["account"] = None
        os.environ.pop("FCM_SERVICE_ACCOUNT", None)
        os.environ.pop("FCM_SERVICE_ACCOUNT_PARAM", None)
        r = lf.lambda_handler(evento({"tokens": ["a"], "title": "t"}), None, post=self.post_ok)
        self.assertEqual(502, r["statusCode"])


if __name__ == "__main__":
    unittest.main()
