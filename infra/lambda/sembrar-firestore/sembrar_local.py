# -*- coding: utf-8 -*-
"""
Siembra los datos de demostracion en Firestore desde tu PC (sin Lambda).
Requisito: FIREBASE_SA_FILE = ruta al JSON de la cuenta de servicio (fuera del repo). Pasos:
  py sembrar_local.py volcar        -> vivo.json (lee hoteles, habitaciones, reservas, ocupacion, cuentas, usuarios)
  py sembrar_local.py estatico      -> hoteles, cuartos, servicios, fotos y lugares nuevos
  py sembrar_local.py reservas      -> reservas pasadas/futuras, ocupacion, resenas (usa vivo.json para no pisar nada)
  py sembrar_local.py limpiar       -> borra todo lo marcado con semilla=demo-v2
"""
import json, os, sys
import lambda_function as lf
import gen_demo

COLS = ["hoteles", "habitaciones", "reservas", "ocupacion", "cuentas", "usuarios", "servicios"]
BASE_NUEVA = os.environ.get("CATALOGO_BASE")     # p. ej. https://<bucket>.s3.us-east-1.amazonaws.com/pub/catalogo/


def main():
    if not (os.environ.get("FIREBASE_SA_FILE") or os.environ.get("FIREBASE_USE_ADC")):
        sys.exit("Define FIREBASE_SA_FILE (JSON de cuenta de servicio) o FIREBASE_USE_ADC=1 (gcloud auth application-default login).")
    modo = sys.argv[1]
    if modo == "volcar":
        vivo = {c: lf.listar(c) for c in COLS}
        json.dump(vivo, open("vivo.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
        print({c: len(v) for c, v in vivo.items()})
    elif modo == "estatico":
        ops = json.load(open("lote_estatico.json", encoding="utf-8")) if os.path.exists("lote_estatico.json") else gen_demo.lote_estatico()
        print(lf.lote(ops))
    elif modo == "reservas":
        vivo = json.load(open("vivo.json", encoding="utf-8"))
        ops, _ = gen_demo.generar_reservas(vivo)
        print(lf.lote(ops))
    elif modo == "limpiar":
        print(lf.limpiar(["reservas", "ocupacion", "resenas", "habitaciones", "hoteles", "servicios", "fotos_hotel", "lugares_cercanos"], gen_demo.SEMILLA))
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
