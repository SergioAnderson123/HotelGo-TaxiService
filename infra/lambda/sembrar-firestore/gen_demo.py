# -*- coding: utf-8 -*-
"""
Genera el lote de datos de demostracion (hoteles, habitaciones, servicios, lugares cercanos, reservas pasadas,
ocupacion y resenas) para la Lambda sembrar-firestore (accion "lote").

Uso:
  py gen_demo.py estatico                      -> lote_estatico.json   (hoteles, habitaciones, servicios, fotos, lugares)
  py gen_demo.py reservas vivo.json            -> lote_reservas.json   (reservas, ocupacion, resenas; evita lo ya ocupado)
`vivo.json` es el volcado de Firestore: {"ocupacion": [...], "reservas": [...], "habitaciones": [...], "hoteles": [...]}
(se obtiene con la accion "listar"). Todo lo generado lleva semilla="demo-v2" para poder borrarlo con la accion "limpiar".
"""
import json, random, sys, datetime as dt
from catalogo_hoteles import H

SEMILLA = "demo-v2"
BASE = "https://hotelgo-fotos-671984136888.s3.us-east-1.amazonaws.com/pub/catalogo/"
HOY = dt.date(2026, 12, 14)
AHORA_MS = 1797250000000

# tipo, imagen, area, adultos, ninos, factor de precio sobre la habitacion Estandar
TIPOS = {
    "Estándar":       ("room_simple", 20, 2, 0, 1.0),
    "Económica":      ("room_economica", 16, 1, 0, 0.7),
    "Doble Superior": ("room_doble_superior", 28, 2, 1, 1.7),
    "Deluxe Vista":   ("room_deluxe_vista", 34, 2, 2, 2.2),
    "Suite":          ("room_suite_imperial", 50, 3, 2, 3.2),
    "Lux":            ("room_lux", 70, 4, 2, 4.6),
}
DISTRIBUCION = ["Estándar"] * 3 + ["Económica"] * 2 + ["Doble Superior"] * 3 + ["Deluxe Vista"] * 2 + ["Suite", "Lux"]
EXTRAS = ["Económica", "Económica", "Deluxe Vista", "Deluxe Vista", "Lux"]   # para los hoteles que ya existian
# hotel existente -> (prefijo, precio de la habitacion Estandar)
EXISTENTES = {2: ("CA", 190), 5: ("MB", 240), 7: ("LT", 210), 8: ("PB", 260)}          # ya tienen 6 cuartos: se les suman los tipos que faltan
SIN_CUARTOS = {3: ("CL", 260), 4: ("TV", 200), 6: ("SU", 280), 9: ("IS", 600)}        # hoteles sin cuartos en Firestore: reciben los 12
# hoteles con historial extra (los nuevos + estos)
CON_HISTORIAL = [h["id"] for h in H] + [2, 3, 4, 5, 6, 7, 8, 9]

NOMBRES = ["Lucía Fernández", "Gabriel Gutiérrez", "Camila Gutiérrez", "Isabel Ramos", "Carolina Ramos", "Diego Salazar", "Mariana Quispe",
 "Sebastián Huamán", "Fernanda Mendoza", "Isabel Vega", "Andrés Paredes", "Valeria Rojas", "Renato Chávez", "Daniela Torres", "Matías Villanueva",
 "Paola Cárdenas", "Joaquín Delgado", "Natalia Rivas", "Esteban Aguilar", "Rocío Medina", "Hugo Cabrera", "Sofía Palomino", "Álvaro Benavides",
 "Milagros Flores", "Cristian Espinoza", "Andrea Campos", "Bruno Salinas", "Karina Zevallos", "Javier Montalvo", "Luciana Arce", "Óscar Bustamante",
 "Alejandra Peña", "Rodrigo Cornejo", "Teresa Alarcón", "Marco Valdivia", "Brenda Ccopa", "Julián Soto", "Pilar Condori", "Ignacio Lozano",
 "Giuliana Prado", "Ernesto Vargas", "Melissa Tapia", "Franco Ibáñez", "Yesenia Mamani", "Leonardo Cueva", "Adriana Bellido", "Samuel Orellana",
 "Flor Huaman", "Nicolás Retamozo", "Ximena Calderón"]
COMENTARIOS = {
 5: ["Todo excelente: la atención, la limpieza y el desayuno. Volveremos.", "Habitación amplia y cómoda, el personal fue muy amable.",
     "Una estadía perfecta, el check-in fue rápido y el traslado al aeropuerto llegó puntual.", "Muy buena ubicación y el hotel superó lo que esperábamos."],
 4: ["Muy buena experiencia, solo mejoraría el wifi en las habitaciones.", "Lindo hotel y buen servicio; el desayuno podría tener más variedad.",
     "Cómodo y limpio. Recomendado para una escapada de fin de semana.", "Buen hotel, personal atento. El ruido de la calle fue lo único."],
 3: ["Estadía correcta; la habitación necesitaba algo de mantenimiento.", "Buena ubicación pero el servicio fue lento en hora punta."],
}
LUGARES = {
 "Cusco": [("Plaza de Armas", "Catedral y templo de la Compañía de Jesús", "0.5 km"), ("Qoricancha", "Templo del Sol, base del convento de Santo Domingo", "0.7 km"), ("Mercado de San Pedro", "Productos andinos y comida local", "1.0 km")],
 "Aguas Calientes": [("Estación de tren", "Salidas a Ollantaytambo y Cusco", "0.3 km"), ("Termas de Aguas Calientes", "Pozas de agua termal entre cerros", "1.2 km"), ("Bus a Machu Picchu", "Paradero de buses a la ciudadela", "0.5 km")],
 "Urubamba": [("Moray", "Terrazas circulares incas", "26 km"), ("Salineras de Maras", "Pozas de sal en la ladera", "28 km"), ("Ollantaytambo", "Fortaleza inca y estación de tren", "20 km")],
 "Puerto Maldonado": [("Lago Sandoval", "Reserva Nacional Tambopata, a 1 h en bote", "40 km"), ("Aeropuerto Padre Aldamiz", "Vuelos a Lima y Cusco", "9 km"), ("Río Tambopata", "Paseos en bote y avistamiento de fauna", "12 km")],
 "Arequipa": [("Plaza de Armas", "Catedral y portales de sillar", "3 km"), ("Monasterio de Santa Catalina", "Ciudadela religiosa del siglo XVI", "3.5 km"), ("Mirador de Yanahuara", "Vista al volcán Misti", "4 km")],
 "Lima": [("Parque Kennedy", "Centro de Miraflores", "2 km"), ("Larcomar", "Centro comercial sobre el acantilado", "2.5 km"), ("Huaca Pucllana", "Pirámide preinca en pleno distrito", "3 km")],
 "Trujillo": [("Plaza de Armas", "Catedral y casonas coloniales", "3 km"), ("Chan Chan", "Ciudadela de adobe de la cultura Chimú", "6 km"), ("Huanchaco", "Playa y caballitos de totora", "12 km")],
 "Chiclayo": [("Museo Tumbas Reales de Sipán", "Joyas de oro del Señor de Sipán", "9 km"), ("Mercado Modelo", "Artesanía y brujería popular", "1 km"), ("Túcume", "Valle de las pirámides", "33 km")],
 "Cajamarca": [("Plaza de Armas", "Catedral y Belén", "0.2 km"), ("Baños del Inca", "Aguas termales", "6 km"), ("Cumbemayo", "Acueducto preinca y bosque de piedras", "20 km")],
 "Huaraz": [("Plaza de Armas", "Centro de la ciudad", "0.3 km"), ("Laguna Llanganuco", "Lagunas turquesa en la Cordillera Blanca", "55 km"), ("Chavín de Huántar", "Sitio arqueológico Patrimonio de la Humanidad", "110 km")],
 "Tarapoto": [("Catarata Ahuashiyacu", "Caída de agua de 40 m", "14 km"), ("Laguna Azul (Sauce)", "Lago para paseos en bote", "52 km"), ("Plaza de Armas", "Centro de Tarapoto", "0.8 km")],
 "Tacna": [("Arco Parabólico", "Monumento al Paseo Cívico", "0.8 km"), ("Pileta Ornamental", "Obra de Eiffel en la Plaza de Armas", "0.5 km"), ("Frontera con Chile", "Paso fronterizo Santa Rosa", "40 km")],
 "Huancayo": [("Plaza Constitución", "Corazón de la ciudad", "0.3 km"), ("Cerrito de la Libertad", "Mirador y parque", "2 km"), ("Feria dominical", "Artesanía del Valle del Mantaro", "1 km")],
 "Ica": [("Laguna de Huacachina", "Oasis rodeado de dunas", "10 km"), ("Bodegas de pisco", "Visitas y degustaciones", "8 km"), ("Museo Regional de Ica", "Momias y textiles Paracas", "5 km")],
 "Chachapoyas": [("Fortaleza de Kuélap", "Ciudadela de la cultura Chachapoyas", "75 km"), ("Catarata de Gocta", "Una de las caídas más altas del mundo", "52 km"), ("Plaza de Armas", "Centro de Chachapoyas", "0.2 km")],
}
TEMPORADAS_BASE = [("Fiestas Patrias", "07-26", "07-30", 30), ("Año Nuevo", "12-26", "01-02", 50), ("Semana Santa", "04-01", "04-08", 25)]


def texto_huespedes(a, n):
    t = "%d Adulto%s" % (a, "" if a == 1 else "s")
    return t + (", %d Niño%s" % (n, "" if n == 1 else "s") if n else "")


def redondear10(x): return float(int(round(x / 10.0)) * 10)


def estable_id(numero):
    """Igual que RoomRepository.stableId (String.hashCode de Java, en valor absoluto)."""
    h = 0
    for c in numero:
        h = (31 * h + ord(c)) & 0xFFFFFFFF
    if h >= 0x80000000: h -= 0x100000000
    return 0 if h == -0x80000000 else abs(h)


def hab_doc(hid, pref, tipo, piso, n, simple):
    img, area, ad, ni, f = TIPOS[tipo]
    numero = "%s-%d%02d" % (pref, piso, n)
    return {"numero": numero, "tipo": tipo, "estado": "available", "precioNoche": redondear10(simple * f), "adultos": ad, "ninos": ni,
            "area": area, "hotelId": hid, "imagen": img, "imagenUrl": BASE + img + ".jpg", "actualizadoEn": AHORA_MS, "semilla": SEMILLA}


def prefijo(h):
    partes = [p for p in h["nombre"].replace("&", " ").split() if p[0].isalpha()]
    return (partes[0][0] + (partes[1][0] if len(partes) > 1 else partes[0][1])).upper() + str(h["id"] % 10)


def op(coleccion, doc_id, campos):
    return {"c": coleccion, "id": str(doc_id), "campos": campos}


def habitaciones_de(h):
    pref = prefijo(h)
    out, cont = [], {}
    for i, t in enumerate(DISTRIBUCION):
        piso = 1 + i // 4
        cont[piso] = cont.get(piso, 0) + 1
        out.append(hab_doc(h["id"], pref, t, piso, cont[piso], h["simple"]))
    return out


def lote_estatico():
    ops, habs_todas = [], []
    rnd = random.Random(11)
    for h in H:
        habs = habitaciones_de(h)
        habs_todas += habs
        for hb in habs: ops.append(op("habitaciones", hb["numero"], hb))
        extra_temp = [("Inti Raymi", "06-20", "06-26", 40)] if h["depto"] == "Cusco" else []
        temporadas = [{"nombre": n, "desde": d, "hasta": a, "recargoPct": r} for n, d, a, r in TEMPORADAS_BASE + extra_temp]
        ops.append(op("hoteles", h["id"], {
            "id": h["id"], "nombre": h["nombre"], "ciudad": h["ciudad"], "estado": "Activo", "valoracion": h["estrellas"], "resenas": 0,
            "habitaciones": len(habs), "ocupacion": 0, "reservasMes": 0, "ingresoMes": 0.0, "direccion": h["direccion"], "descripcion": h["desc"],
            "imagen": "hotel_" + h["slug"], "imagenUrl": BASE + "hotel_%s.jpg" % h["slug"], "latitud": h["lat"], "longitud": h["lon"],
            "admiteMascotas": h["masc"], "admiteNinos": h["nin"], "aptoDiscapacidad": h["disc"], "taxiAdmiteMascotas": h["masc"],
            "taxiAdmiteNinos": h["nin"], "taxiAptoDiscapacidad": h["disc"], "taxiMontoMinimo": float(max(150, int(round(h["simple"] * 2.4 / 50.0)) * 50)),
            "trasladoIda": True, "trasladoVuelta": True, "telefono": h["tel"], "cadena": h["cadena"], "sede": h["ciudad"],
            "temporadas": temporadas, "semilla": SEMILLA}))
        servicios = [("Taxi al aeropuerto", "Traslado del hotel al aeropuerto. Gratis si la reserva supera el monto mínimo.", 40.0, "plane"),
                     ("Desayuno buffet", "Desayuno con productos regionales, de 6:30 a 10:00.", 35.0, "restaurant"),
                     ("Spa y masajes", "Masaje de 50 minutos con aceites naturales.", round(h["simple"] * 0.45 / 5) * 5.0, "spa"),
                     ("Excursión guiada", "Visita guiada a los atractivos cercanos con transporte.", round(h["simple"] * 0.4 / 5) * 5.0, "tour")]
        for i, (n, d, p, ic) in enumerate(servicios, 1):
            ops.append(op("servicios", "%d_%d" % (h["id"], i), {"hotelId": h["id"], "id": i, "nombre": n, "descripcion": d, "precio": p, "pagado": False,
                                                                "icono": ic, "imagenes": [], "actualizadoEn": AHORA_MS, "disponible": True, "semilla": SEMILLA}))
        ops.append(op("fotos_hotel", "%d_1" % h["id"], {"id": 1, "hotelId": h["id"], "uri": BASE + "hotel_%s.jpg" % h["slug"], "caption": h["nombre"],
                                                        "actualizadoEn": AHORA_MS, "semilla": SEMILLA}))
        for i, (n, d, dist) in enumerate(LUGARES.get(h["ciudad"], []), 1):
            ops.append(op("lugares_cercanos", "%d_%d" % (h["id"], i), {"id": i, "hotelId": h["id"], "nombre": n, "descripcion": d, "distancia": dist,
                                                                         "actualizadoEn": AHORA_MS, "semilla": SEMILLA}))
    for hid, (pref, simple) in SIN_CUARTOS.items():
        cont = {}
        for i, t in enumerate(DISTRIBUCION):
            piso = 1 + i // 4; cont[piso] = cont.get(piso, 0) + 1
            hb = hab_doc(hid, pref, t, piso, cont[piso], simple); ops.append(op("habitaciones", hb["numero"], hb))
    # Hoteles que ya existian: se les agregan los tipos de cuarto que faltaban
    for hid, (pref, simple) in EXISTENTES.items():
        for i, t in enumerate(EXTRAS, 1):
            hb = hab_doc(hid, pref, t, 4, i, simple)
            ops.append(op("habitaciones", hb["numero"], hb))
    return ops


def cod_unico(rnd, usados):
    CH = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    while True:
        c = "HG-" + "".join(rnd.choice(CH) for _ in range(6))
        if c not in usados:
            usados.add(c)
            return c


def generar_reservas(vivo):
    rnd = random.Random(2026)
    ocup = {(o["hotelId"], o["habitacionId"], o["fecha"]) for o in vivo.get("ocupacion", [])}
    usados = {r["id"] for r in vivo.get("reservas", [])}
    # Las reservas que ya existen (incluso las pasadas, que no tienen documento en "ocupacion") tambien bloquean esas noches
    for r in vivo.get("reservas", []):
        if str(r.get("estado", "")).lower() == "cancelled": continue
        try:
            ini, fin = dt.date.fromisoformat(r["checkIn"]), dt.date.fromisoformat(r["checkOut"])
        except (KeyError, ValueError):
            continue
        for hab in (r.get("habitacionIds") or [r.get("habitacionId")]):
            d = ini
            while d < fin:
                ocup.add((r.get("hotelId"), hab, d.isoformat())); d += dt.timedelta(days=1)
    habs_vivas = [x for x in vivo.get("habitaciones", []) if x.get("hotelId")]
    # habitaciones a considerar = las vivas + las nuevas del catalogo
    por_hotel = {}
    for x in habs_vivas: por_hotel.setdefault(x["hotelId"], {})[x["numero"] if "numero" in x else x["id"]] = x
    for h in H:
        for hb in habitaciones_de(h): por_hotel.setdefault(h["id"], {})[hb["numero"]] = hb
    for hid, (pref, simple) in EXISTENTES.items():
        for i, t in enumerate(EXTRAS, 1):
            hb = hab_doc(hid, pref, t, 4, i, simple); por_hotel.setdefault(hid, {})[hb["numero"]] = hb
    for hid, (pref, simple) in SIN_CUARTOS.items():
        cont = {}
        for i, t in enumerate(DISTRIBUCION):
            piso = 1 + i // 4; cont[piso] = cont.get(piso, 0) + 1
            hb = hab_doc(hid, pref, t, piso, cont[piso], simple); por_hotel.setdefault(hid, {})[hb["numero"]] = hb
    nombre_hotel = {h["id"]: h["nombre"] for h in H}
    for x in vivo.get("hoteles", []): nombre_hotel.setdefault(int(x["id"]) if str(x["id"]).isdigit() else x["id"], x.get("nombre", ""))
    ops, stats = [], {}
    clientes = [("demo_cli_%02d" % (i + 1), n, "+51 900 100 %03d" % (i + 1)) for i, n in enumerate(NOMBRES)]
    meses = [(2026, m) for m in range(7, 13)]
    FACT = {6: 0.9, 7: 1.2, 8: 1.1, 9: 0.9, 10: 0.95, 11: 1.0, 12: 1.05}
    for hid in CON_HISTORIAL:
        habs = list(por_hotel.get(hid, {}).values())
        if not habs: continue
        pop = rnd.uniform(0.10, 0.24)
        reservas_h = []
        for (a, m) in meses:
            dias = (dt.date(a + (m == 12), 1 if m == 12 else m + 1, 1) - dt.date(a, m, 1)).days
            meta = pop * FACT[m] * len(habs) * dias
            logradas, intentos = 0, 0
            while logradas < meta and intentos < 4000:
                intentos += 1
                hb = rnd.choice(habs)
                noches = rnd.choice([1, 1, 2, 2, 2, 3, 3, 4, 5])
                ini = dt.date(a, m, rnd.randint(1, dias))
                fin = ini + dt.timedelta(days=noches)
                if m == 12 and ini >= HOY - dt.timedelta(days=1): continue          # el resto de diciembre se llena aparte
                if fin > HOY: continue
                hid_hab = estable_id(hb["numero"])
                fechas = [(ini + dt.timedelta(days=k)).isoformat() for k in range(noches)]
                if any((hid, hid_hab, f) in ocup for f in fechas): continue
                for f in fechas: ocup.add((hid, hid_hab, f))
                cli = rnd.choice(clientes)
                adultos = rnd.randint(1, max(1, hb["adultos"])); ninos = rnd.randint(0, hb["ninos"]) if rnd.random() < 0.3 else 0
                total = round(hb["precioNoche"] * noches * 1.18, 2)
                estado = "Cancelled" if rnd.random() < 0.08 else "Completed"
                if estado == "Cancelled":
                    for f in fechas: ocup.discard((hid, hid_hab, f))
                cod = cod_unico(rnd, usados)
                reservas_h.append(dict(cod=cod, hb=hb, ini=ini, fin=fin, noches=noches, cli=cli, adultos=adultos, ninos=ninos, total=total, estado=estado, fechas=fechas, hid_hab=hid_hab))
                logradas += noches
        # Reservas futuras (confirmadas / pendientes) del 16 al 31 de diciembre: pocas, solo en huecos libres
        for _ in range(rnd.randint(3, 7)):
            hb = rnd.choice(habs); noches = rnd.choice([2, 2, 3, 4])
            ini = HOY + dt.timedelta(days=rnd.randint(3, 15)); fin = ini + dt.timedelta(days=noches)
            hid_hab = estable_id(hb["numero"]); fechas = [(ini + dt.timedelta(days=k)).isoformat() for k in range(noches)]
            if any((hid, hid_hab, f) in ocup for f in fechas): continue
            for f in fechas: ocup.add((hid, hid_hab, f))
            cli = rnd.choice(clientes)
            reservas_h.append(dict(cod=cod_unico(rnd, usados), hb=hb, ini=ini, fin=fin, noches=noches, cli=cli, adultos=min(2, hb["adultos"]), ninos=0,
                                   total=round(hb["precioNoche"] * noches * 1.18, 2), estado=rnd.choice(["Confirmed", "Confirmed"] if hid in (1, 5) else ["Confirmed", "Confirmed", "Pending"]), fechas=fechas, hid_hab=hid_hab))
        calif, mes_ing, mes_res, noches_dic = [], 0.0, 0, 0
        for r in reservas_h:
            ahora = int(dt.datetime.combine(r["fin"], dt.time(11, 0)).timestamp() * 1000) if r["estado"] == "Completed" else AHORA_MS
            campos = {"codigo": r["cod"], "hotelId": hid, "hotel": nombre_hotel.get(hid, ""), "habitacionId": r["hid_hab"], "habitacionIds": [r["hid_hab"]],
                      "huespedes": texto_huespedes(r["adultos"], r["ninos"]), "ninos": r["ninos"], "mascotas": 0, "necesitaAccesible": False, "estado": r["estado"],
                      "checkIn": r["ini"].isoformat(), "checkOut": r["fin"].isoformat(), "noches": r["noches"], "actualizadoEn": ahora,
                      "clienteUid": r["cli"][0], "habitacion": r["hb"]["tipo"], "huesped": r["cli"][1], "telefono": r["cli"][2], "total": r["total"],
                      "servicios": [], "semilla": SEMILLA}
            if r["estado"] == "Completed": campos["checkinEn"] = int(dt.datetime.combine(r["ini"], dt.time(14, 0)).timestamp() * 1000)
            ops.append(op("reservas", r["cod"], campos))
            if r["estado"] != "Cancelled" and r["fin"] > HOY:      # solo las estadias futuras bloquean disponibilidad
                for f in r["fechas"]:
                    ops.append(op("ocupacion", "h%d_r%d_%s" % (hid, r["hid_hab"], f), {"hotelId": hid, "habitacionId": r["hid_hab"], "fecha": f,
                                                                                         "reservaCodigo": r["cod"], "clienteUid": r["cli"][0], "semilla": SEMILLA}))
            if r["estado"] == "Completed" and rnd.random() < 0.3:
                nota = rnd.choices([5, 4, 3], [0.55, 0.35, 0.10])[0]
                calif.append(nota)
                ops.append(op("resenas", "R-" + r["cod"], {"codigo": "R-" + r["cod"], "hotelId": hid, "autor": r["cli"][1], "calificacion": nota,
                                                           "comentario": rnd.choice(COMENTARIOS[nota]), "estancia": "%s · %d noche%s" % (r["hb"]["tipo"], r["noches"], "s" if r["noches"] > 1 else ""),
                                                           "fecha": r["fin"].isoformat(), "clienteUid": r["cli"][0], "creadoEn": int(dt.datetime.combine(r["fin"], dt.time(18, 0)).timestamp() * 1000),
                                                           "semilla": SEMILLA}))
            if r["estado"] in ("Completed", "Confirmed") and r["ini"].month == 12 and r["ini"].year == 2026:
                mes_ing += r["total"]; mes_res += 1
            if r["estado"] in ("Completed", "Confirmed"):
                for f in r["fechas"]:
                    if f.startswith("2026-12"): noches_dic += 1
        if hid in {h["id"] for h in H}:      # estadisticas de la ficha de los hoteles nuevos (los viejos conservan las suyas)
            prom = round(sum(calif) / len(calif), 1) if calif else 4.5
            ops.append(op("hoteles", hid, {"valoracion": prom, "resenas": len(calif), "ocupacion": int(min(100, round(noches_dic * 100.0 / (len(habs) * 31)))),
                                           "reservasMes": mes_res, "ingresoMes": round(mes_ing, 2)}))
        stats[hid] = {"reservas": len(reservas_h), "resenas": len(calif)}
    return ops, stats


if __name__ == "__main__":
    modo = sys.argv[1]
    if modo == "estatico":
        ops = lote_estatico()
        json.dump(ops, open("lote_estatico.json", "w", encoding="utf-8"), ensure_ascii=False)
        print("operaciones:", len(ops))
    else:
        vivo = json.load(open(sys.argv[2], encoding="utf-8"))
        ops, stats = generar_reservas(vivo)
        json.dump(ops, open("lote_reservas.json", "w", encoding="utf-8"), ensure_ascii=False)
        print("operaciones:", len(ops), stats)


# Hoteles originales (ids 3, 4, 6, 7, 8, 9) que estaban sin direccion, ubicacion ni servicios: solo se completan esos campos
COMPLETAR = {
    3: dict(dir="Fundo Puye s/n, Yanque, Valle del Colca, Arequipa", lat=-15.6256, lon=-71.6590, simple=260, tel="+51 54 202 000", masc=True, nin=True, disc=False, ciudad="Colca"),
    4: dict(dir="Av. Loreto 649, Piura", lat=-5.1945, lon=-80.6328, simple=200, tel="+51 73 305 000", masc=False, nin=True, disc=False, ciudad="Piura"),
    6: dict(dir="Av. José Larco 1200, Miraflores, Lima", lat=-12.1235, lon=-77.0305, simple=280, tel="+51 1 610 5000", masc=True, nin=True, disc=True, ciudad="Lima"),
    7: dict(dir="Isla Esteves s/n, Puno", lat=-15.8219, lon=-69.9965, simple=210, tel="+51 51 367 000", masc=False, nin=True, disc=True, ciudad="Puno"),
    8: dict(dir="Av. Paracas 173, Paracas, Ica", lat=-13.8333, lon=-76.2500, simple=260, tel="+51 56 581 000", masc=True, nin=True, disc=True, ciudad="Paracas"),
    9: dict(dir="Carretera a Lago Sandoval Km 15, Puerto Maldonado", lat=-12.5900, lon=-69.1800, simple=600, tel="+51 82 572 100", masc=False, nin=False, disc=False, ciudad="Puerto Maldonado"),
}
LUGARES.update({
    "Colca": [("Cruz del Cóndor", "Mirador para ver el vuelo de los cóndores", "38 km"), ("Aguas termales de La Calera", "Pozas termales en Chivay", "20 km"), ("Pueblo de Yanque", "Iglesia colonial y danza del Wititi", "1 km")],
    "Piura": [("Plaza de Armas de Piura", "Catedral y portales", "1.5 km"), ("Catacaos", "Pueblo artesano de orfebrería y picanterías", "12 km"), ("Playa de Colán", "Iglesia colonial y playa", "55 km")],
    "Puno": [("Islas flotantes de los Uros", "Islas de totora en el lago Titicaca", "7 km"), ("Taquile", "Isla de tejidos Patrimonio Inmaterial", "35 km"), ("Sillustani", "Torres funerarias chullpas", "35 km")],
    "Paracas": [("Islas Ballestas", "Paseo en bote para ver lobos marinos y aves", "3 km"), ("Reserva Nacional de Paracas", "Desierto frente al mar", "5 km"), ("Playa La Mina", "Playa de la reserva", "10 km")],
})


def completar_existentes():
    ops = []
    for hid, c in COMPLETAR.items():
        ops.append(op("hoteles", hid, {
            "direccion": c["dir"], "latitud": c["lat"], "longitud": c["lon"], "telefono": c["tel"], "admiteMascotas": c["masc"], "admiteNinos": c["nin"],
            "aptoDiscapacidad": c["disc"], "taxiAdmiteMascotas": c["masc"], "taxiAdmiteNinos": c["nin"], "taxiAptoDiscapacidad": c["disc"],
            "taxiMontoMinimo": float(max(150, int(round(c["simple"] * 2.4 / 50.0)) * 50)), "trasladoIda": True, "trasladoVuelta": True,
            "temporadas": [{"nombre": n, "desde": d, "hasta": a, "recargoPct": r} for n, d, a, r in TEMPORADAS_BASE], "semilla": SEMILLA}))
        servicios = [("Taxi al aeropuerto", "Traslado del hotel al aeropuerto. Gratis si la reserva supera el monto mínimo.", 40.0, "plane"),
                     ("Desayuno buffet", "Desayuno con productos regionales, de 6:30 a 10:00.", 35.0, "restaurant"),
                     ("Spa y masajes", "Masaje de 50 minutos con aceites naturales.", round(c["simple"] * 0.45 / 5) * 5.0, "spa"),
                     ("Excursión guiada", "Visita guiada a los atractivos cercanos con transporte.", round(c["simple"] * 0.4 / 5) * 5.0, "tour")]
        for i, (n, d, p, ic) in enumerate(servicios, 1):
            ops.append(op("servicios", "%d_%d" % (hid, i), {"hotelId": hid, "id": i, "nombre": n, "descripcion": d, "precio": p, "pagado": False, "icono": ic,
                                                            "imagenes": [], "actualizadoEn": AHORA_MS, "disponible": True, "semilla": SEMILLA}))
        for i, (n, d, dist) in enumerate(LUGARES.get(c["ciudad"], []), 1):
            ops.append(op("lugares_cercanos", "%d_%d" % (hid, i), {"id": i, "hotelId": hid, "nombre": n, "descripcion": d, "distancia": dist, "actualizadoEn": AHORA_MS, "semilla": SEMILLA}))
    return ops
