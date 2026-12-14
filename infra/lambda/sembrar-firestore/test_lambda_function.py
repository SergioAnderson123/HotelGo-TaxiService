"""Pruebas sin red:  python -m unittest test_lambda_function.py"""
import json
import unittest

import lambda_function as lf


class PruebasSembrar(unittest.TestCase):
    def test_conversion_ida_y_vuelta(self):
        v = {"a": 1, "b": 2.5, "c": "x", "d": True, "e": None, "f": [1, "z"], "g": {"h": 3}}
        f = {k: lf.a_valor(x) for k, x in v.items()}
        self.assertEqual(v, {k: lf.de_valor(x) for k, x in f.items()})

    def test_bool_no_se_confunde_con_entero(self):
        self.assertEqual({"booleanValue": True}, lf.a_valor(True))
        self.assertEqual({"integerValue": "1"}, lf.a_valor(1))

    def test_siembra_asigna_hotelId_e_imagen_solo_donde_falta_y_crea_lo_nuevo(self):
        escrituras = []
        existentes = [{"id": "Hab. 101", "tipo": "Doble Superior"},
                      {"id": "Hab. 102", "tipo": "Suite Presidencial", "hotelId": 9, "imagen": "propia"},
                      {"id": "Hab. 103", "tipo": "Simple"}]
        seed = {"asignarHotelId": 1, "imagenPorTipo": {"simple": "room_simple", "doble": "room_doble_superior", "suite": "room_suite_imperial"},
                "baseImagenes": "https://b/pub/catalogo/", "hoteles": [{"id": 11, "nombre": "Nuevo"}],
                "habitaciones": [{"numero": "PI-101", "hotelId": 11}]}
        r = lf.sembrar(seed, parchar=lambda c, i, campos: escrituras.append((c, i, campos)), lista=lambda c: existentes)

        por_id = {(c, i): campos for c, i, campos in escrituras}
        self.assertEqual({"hotelId": 1, "imagen": "room_doble_superior", "imagenUrl": "https://b/pub/catalogo/room_doble_superior.jpg"},
                         por_id[("habitaciones", "Hab. 101")])
        self.assertNotIn(("habitaciones", "Hab. 102"), por_id)         # ya tenia hotel e imagen: no se toca
        self.assertEqual("room_simple", por_id[("habitaciones", "Hab. 103")]["imagen"])
        self.assertEqual({"id": 11, "nombre": "Nuevo"}, por_id[("hoteles", "11")])
        self.assertEqual({"numero": "PI-101", "hotelId": 11}, por_id[("habitaciones", "PI-101")])
        self.assertEqual(2, r["habitacionesConHotelId"])

    def test_el_seed_real_es_coherente(self):
        seed = lf.cargar_seed()
        numeros = [h["numero"] for h in seed["habitaciones"]]
        self.assertEqual(len(numeros), len(set(numeros)), "numero (id del documento) repetido")
        ids = {h["id"] for h in seed["hoteles"]}
        for hab in seed["habitaciones"]:
            self.assertTrue(hab["hotelId"] in ids | set(range(1, 11)), hab)
            self.assertGreater(hab["precioNoche"], 0)
        for h in seed["hoteles"]:
            if h.get("imagen"):
                self.assertTrue(h["imagenUrl"].endswith(h["imagen"] + ".jpg"))
            self.assertTrue(-90 <= h["latitud"] <= 90 and -180 <= h["longitud"] <= 180)

    def test_no_hay_fotos_perdidas(self):
        import os
        seed = lf.cargar_seed()
        usadas = {h["imagen"] for h in seed["hoteles"] if h.get("imagen")} | {h["imagen"] for h in seed["habitaciones"]}
        disponibles = {f[:-4] for f in os.listdir(os.path.join(lf.AQUI, "imagenes"))}
        self.assertEqual(set(), usadas - disponibles)


if __name__ == "__main__":
    unittest.main()


class PruebasLote(unittest.TestCase):
    def test_construir_escritura_solo_campos_indicados(self):
        w = lf.construir_escritura({"c": "reservas", "id": "HG-AB12", "campos": {"total": 10.5, "estado": "completed"}})
        self.assertTrue(w["update"]["name"].endswith("/reservas/HG-AB12"))
        self.assertEqual(sorted(w["updateMask"]["fieldPaths"]), ["estado", "total"])
        self.assertEqual(w["update"]["fields"]["total"], {"doubleValue": 10.5})

    def test_lote_se_parte_en_bloques_de_400(self):
        enviados = []
        ops = [{"c": "ocupacion", "id": str(i), "campos": {"n": i}} for i in range(850)]
        r = lf.lote(ops, enviar=lambda ws: (enviados.append(len(ws)) or (len(ws), [])))
        self.assertEqual(enviados, [400, 400, 50])
        self.assertEqual(r["escritas"], 850)

    def test_limpiar_borra_solo_la_semilla(self):
        borrados = []
        docs = [{"id": "a", "semilla": "demo-v2"}, {"id": "b"}, {"id": "c", "semilla": "otra"}]
        r = lf.limpiar(["reservas"], "demo-v2", lista=lambda c: docs, enviar=lambda ws: borrados.extend(ws))
        self.assertEqual(r, {"reservas": 1})
        self.assertEqual(len(borrados), 1)
