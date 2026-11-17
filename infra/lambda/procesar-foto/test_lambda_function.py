"""Pruebas sin red ni AWS:  pip install pillow  y luego  python -m unittest test_lambda_function.py"""
import base64
import io
import json
import os
import unittest

from PIL import Image

import lambda_function as lf

UID = "uid-taxista_1"
ID = "a" * 32


def imagen(formato="JPEG", tam=(2000, 1000), color=(200, 30, 30), modo="RGB", exif=None):
    img = Image.new(modo, tam, color)
    b = io.BytesIO()
    kw = {"exif": exif} if exif else {}
    img.save(b, formato, **kw)
    return b.getvalue()


class S3Falso:
    def __init__(self, objetos=None):
        self.objetos = dict(objetos or {})
        self.borrados = []
        self.puts = {}
        self.post_args = None

    def get_object(self, Bucket, Key):
        return {"Body": io.BytesIO(self.objetos[Key])}

    def put_object(self, Bucket, Key, Body, ContentType, CacheControl):
        self.puts[Key] = (Body, ContentType, CacheControl)

    def delete_object(self, Bucket, Key):
        self.borrados.append(Key)

    def generate_presigned_post(self, **kw):
        self.post_args = kw
        return {"url": "https://bucket.s3.amazonaws.com/", "fields": dict(kw["Fields"], key=kw["Key"], policy="p")}


def evento_s3(key):
    return {"Records": [{"s3": {"bucket": {"name": "b"}, "object": {"key": key}}}]}


def http(payload, secreto="s3creto"):
    return {"headers": {"X-Fotos-Secret": secreto}, "body": json.dumps(payload)}


class PruebasProcesamiento(unittest.TestCase):
    def setUp(self):
        os.environ["FOTOS_BUCKET"] = "hotelgo-fotos"
        os.environ["FOTOS_SECRET"] = "s3creto"
        os.environ["FOTOS_REGION"] = "us-east-1"
        os.environ.pop("FOTOS_PUBLIC_BASE", None)

    def test_reduce_la_foto_y_genera_miniatura_jpeg(self):
        principal, mini = lf.procesar_imagen(imagen(tam=(3000, 2000)))
        a = Image.open(io.BytesIO(principal))
        m = Image.open(io.BytesIO(mini))
        self.assertEqual("JPEG", a.format)
        self.assertEqual(lf.LADO_MAX, max(a.size))
        self.assertEqual(lf.LADO_MINIATURA, max(m.size))

    def test_no_agranda_las_imagenes_pequenas(self):
        principal, _ = lf.procesar_imagen(imagen(tam=(400, 300)))
        self.assertEqual((400, 300), Image.open(io.BytesIO(principal)).size)

    def test_acepta_png_con_transparencia_y_webp(self):
        lf.procesar_imagen(imagen("PNG", modo="RGBA", color=(0, 0, 0, 0)))
        lf.procesar_imagen(imagen("WEBP"))

    def test_quita_los_metadatos_exif_y_respeta_la_orientacion(self):
        exif = Image.Exif()
        exif[0x0112] = 6          # rotada 90 grados
        exif[0x010F] = "MarcaSecreta"
        principal, _ = lf.procesar_imagen(imagen(tam=(200, 100), exif=exif.tobytes()))
        res = Image.open(io.BytesIO(principal))
        self.assertEqual((100, 200), res.size)           # la rotacion se aplico
        self.assertEqual(0, len(res.getexif()))          # y ya no hay metadatos
        self.assertNotIn(b"MarcaSecreta", principal)

    def test_rechaza_lo_que_no_es_una_imagen(self):
        for datos in (b"%PDF-1.4 hola", b"<script>alert(1)</script>", b"", imagen()[:100]):
            with self.assertRaises(lf.ImagenInvalida, msg=datos[:12]):
                lf.procesar_imagen(datos)

    def test_rechaza_formatos_no_permitidos_y_archivos_enormes(self):
        with self.assertRaises(lf.ImagenInvalida):
            lf.procesar_imagen(imagen("GIF", modo="P", color=1))
        with self.assertRaises(lf.ImagenInvalida):
            lf.procesar_imagen(b"\xff\xd8\xff" + b"0" * (lf.MAX_BYTES + 10))

    def test_evento_de_s3_publica_las_dos_versiones_y_borra_el_original(self):
        key = "raw/%s/%s.png" % (UID, ID)
        s3 = S3Falso({key: imagen("PNG")})
        r = lf.lambda_handler(evento_s3(key), s3=s3)
        self.assertTrue(r["procesados"][0]["ok"])
        self.assertEqual({"pub/%s/%s.jpg" % (UID, ID), "pub/%s/%s_thumb.jpg" % (UID, ID)}, set(s3.puts))
        cuerpo, tipo, cache = s3.puts["pub/%s/%s.jpg" % (UID, ID)]
        self.assertEqual("image/jpeg", tipo)
        self.assertIn("immutable", cache)
        self.assertEqual([key], s3.borrados)

    def test_evento_con_un_archivo_falso_no_publica_nada_pero_borra_el_original(self):
        key = "raw/%s/%s.jpg" % (UID, ID)
        s3 = S3Falso({key: b"esto no es una foto"})
        r = lf.lambda_handler(evento_s3(key), s3=s3)
        self.assertFalse(r["procesados"][0]["ok"])
        self.assertEqual({}, s3.puts)
        self.assertEqual([key], s3.borrados)

    def test_evento_ignora_rutas_inesperadas_sin_tocarlas(self):
        s3 = S3Falso()
        for key in ("pub/%s/%s.jpg" % (UID, ID), "raw/../%s.jpg" % ID, "raw/%s/no-es-uuid.jpg" % UID,
                    "raw/%s/x/%s.jpg" % (UID, ID)):
            lf.lambda_handler(evento_s3(key), s3=s3)
        self.assertEqual([], s3.borrados)
        self.assertEqual({}, s3.puts)

    # ---- HTTP ----

    def test_http_rechaza_sin_secreto_o_con_secreto_incorrecto(self):
        self.assertEqual(401, lf.lambda_handler(http({"accion": "presign"}, secreto="otro"), s3=S3Falso())["statusCode"])
        self.assertEqual(401, lf.lambda_handler({"headers": {}, "body": "{}"}, s3=S3Falso())["statusCode"])
        os.environ["FOTOS_SECRET"] = ""
        self.assertEqual(401, lf.lambda_handler(http({}, secreto=""), s3=S3Falso())["statusCode"])

    def test_presign_devuelve_post_con_limite_de_tamano_y_tipo(self):
        s3 = S3Falso()
        r = lf.lambda_handler(http({"accion": "presign", "uid": UID, "tipo": "perfil", "contentType": "image/jpeg"}), s3=s3)
        self.assertEqual(200, r["statusCode"])
        cuerpo = json.loads(r["body"])
        self.assertTrue(cuerpo["key"].startswith("raw/%s/" % UID))
        self.assertTrue(cuerpo["key"].endswith(".jpg"))
        self.assertIn(["content-length-range", 1, lf.MAX_BYTES], s3.post_args["Conditions"])
        self.assertIn(["eq", "$Content-Type", "image/jpeg"], s3.post_args["Conditions"])
        foto_id = cuerpo["key"].split("/")[2].split(".")[0]
        self.assertEqual("https://hotelgo-fotos.s3.us-east-1.amazonaws.com/pub/%s/%s.jpg" % (UID, foto_id), cuerpo["publicUrl"])
        self.assertTrue(cuerpo["thumbUrl"].endswith("_thumb.jpg"))

    def test_presign_valida_uid_tipo_y_contenido(self):
        casos = [{"uid": "../x", "tipo": "perfil", "contentType": "image/jpeg"},
                 {"uid": UID, "tipo": "otra", "contentType": "image/jpeg"},
                 {"uid": UID, "tipo": "perfil", "contentType": "application/pdf"},
                 {"uid": UID, "tipo": "perfil", "contentType": "text/html"}]
        for c in casos:
            r = lf.lambda_handler(http(dict(c, accion="presign")), s3=S3Falso())
            self.assertEqual(400, r["statusCode"], c)

    def test_subir_procesa_una_foto_en_base64(self):
        s3 = S3Falso()
        data_url = "data:image/jpeg;base64," + base64.b64encode(imagen()).decode()
        r = lf.lambda_handler(http({"accion": "subir", "uid": UID, "tipo": "perfil", "dataUrl": data_url}), s3=s3)
        self.assertEqual(200, r["statusCode"])
        self.assertEqual(2, len(s3.puts))
        self.assertIn("/pub/%s/" % UID, json.loads(r["body"])["publicUrl"])

    def test_subir_rechaza_basura_con_422_y_formato_roto_con_400(self):
        s3 = S3Falso()
        falso = "data:image/jpeg;base64," + base64.b64encode(b"no soy una imagen").decode()
        self.assertEqual(422, lf.lambda_handler(http({"accion": "subir", "uid": UID, "dataUrl": falso}), s3=s3)["statusCode"])
        self.assertEqual(400, lf.lambda_handler(http({"accion": "subir", "uid": UID, "dataUrl": "hola"}), s3=s3)["statusCode"])
        self.assertEqual({}, s3.puts)

    def test_accion_desconocida_es_400(self):
        r = lf.lambda_handler(http({"accion": "borrar-todo", "uid": UID}), s3=S3Falso())
        self.assertEqual(400, r["statusCode"])

    def test_base_publica_configurable(self):
        os.environ["FOTOS_PUBLIC_BASE"] = "https://cdn.ejemplo.com/"
        self.assertEqual("https://cdn.ejemplo.com/pub/%s/%s.jpg" % (UID, ID), lf._url_publica(UID, ID))


if __name__ == "__main__":
    unittest.main()
