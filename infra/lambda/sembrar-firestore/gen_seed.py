"""Genera seed.json (hoteles completos, hoteles nuevos y habitaciones) para la Lambda sembrar-firestore."""
import json

BASE = "https://hotelgo-fotos-058264519009.s3.us-east-1.amazonaws.com/pub/catalogo/"


def hotel(id_, imagen=None, **campos):
    h = {"id": id_, **campos}
    if imagen:
        h["imagen"] = imagen                       # nombre del recurso dentro de la app (respaldo sin internet)
        h["imagenUrl"] = BASE + imagen + ".jpg"    # copia en S3
    return h


# Hoteles que ya existen en Firestore (ids 1-10): se COMPLETAN, no se reemplazan (los campos que no se listan se conservan)
hoteles = [
    hotel(1, "hotel_kuntur_wasi", direccion="Calle Saphi 482, Centro Histórico, Cusco", resenas=214,
          descripcion="Hotel boutique de 24 habitaciones a dos cuadras de la Plaza de Armas, con patio colonial, desayuno andino y traslado gratuito al aeropuerto de Cusco.",
          latitud=-13.5170, longitud=-71.9785, admiteMascotas=False, admiteNinos=True, aptoDiscapacidad=True,
          taxiAdmiteMascotas=False, taxiAdmiteNinos=True, taxiAptoDiscapacidad=True, taxiMontoMinimo=300.0),
    hotel(2, "hotel_casa_andina", direccion="Av. La Paz 463, Miraflores, Lima", resenas=530,
          descripcion="Hotel moderno a pocos pasos del Malecón de Miraflores. Gimnasio, restaurante de cocina peruana y servicio de taxi al aeropuerto Jorge Chávez.",
          latitud=-12.1219, longitud=-77.0297, admiteMascotas=True, admiteNinos=True, aptoDiscapacidad=True,
          taxiAdmiteMascotas=True, taxiAdmiteNinos=True, taxiAptoDiscapacidad=True, taxiMontoMinimo=250.0),
    hotel(4, "hotel_tierra_viva", direccion="Av. Loreto 649, Piura", resenas=96,
          descripcion="Hotel de ciudad con piscina y salones de eventos, ideal para viajes de negocios en el norte del país.",
          latitud=-5.1945, longitud=-80.6328, admiteMascotas=False, admiteNinos=True, aptoDiscapacidad=False,
          taxiAdmiteMascotas=False, taxiAdmiteNinos=True, taxiAptoDiscapacidad=False, taxiMontoMinimo=200.0),
    hotel(5, "hotel_mancora_beach", direccion="Antigua Panamericana Norte Km 1164, Máncora", resenas=187,
          descripcion="Casa de playa frente al mar con terraza, piscina y desayuno incluido. Surf, kitesurf y atardeceres desde la habitación.",
          latitud=-4.1033, longitud=-81.0453, admiteMascotas=True, admiteNinos=True, aptoDiscapacidad=False,
          taxiAdmiteMascotas=True, taxiAdmiteNinos=True, taxiAptoDiscapacidad=False, taxiMontoMinimo=350.0),
    hotel(7, direccion="Isla Esteves s/n, Puno", resenas=301,
          descripcion="Resort sobre una isla en el lago Titicaca, con vistas al altiplano, spa y restaurante panorámico.",
          latitud=-15.8219, longitud=-69.9965, admiteMascotas=False, admiteNinos=True, aptoDiscapacidad=True,
          taxiAdmiteMascotas=False, taxiAdmiteNinos=True, taxiAptoDiscapacidad=True, taxiMontoMinimo=300.0),
    hotel(8, direccion="Av. Paracas 173, Paracas, Ica", resenas=244,
          descripcion="Resort frente a la bahía de Paracas, con piscina, club de playa y excursiones a las Islas Ballestas.",
          latitud=-13.8333, longitud=-76.2500, admiteMascotas=True, admiteNinos=True, aptoDiscapacidad=True,
          taxiAdmiteMascotas=True, taxiAdmiteNinos=True, taxiAptoDiscapacidad=True, taxiMontoMinimo=400.0),
    # Hoteles nuevos
    hotel(11, "hotel_palacio_inka", nombre="Palacio Inka Cusco", ciudad="Cusco", estado="Activo", valoracion=4.9,
          resenas=412, habitaciones=6, ocupacion=82, reservasMes=198, ingresoMes=87400.0,
          direccion="Plazoleta Santo Domingo 259, Cusco",
          descripcion="Antigua casona colonial frente al Qoricancha convertida en hotel de lujo: suites con calefacción, spa andino y desayuno buffet.",
          latitud=-13.5199, longitud=-71.9753, admiteMascotas=False, admiteNinos=True, aptoDiscapacidad=True,
          taxiAdmiteMascotas=False, taxiAdmiteNinos=True, taxiAptoDiscapacidad=True, taxiMontoMinimo=500.0),
    hotel(12, "hotel_mirador_apus", nombre="Mirador de los Apus", ciudad="Valle Sagrado", estado="Activo",
          valoracion=4.7, resenas=158, habitaciones=6, ocupacion=74, reservasMes=96, ingresoMes=41200.0,
          direccion="Carretera Urubamba - Ollantaytambo Km 3, Urubamba",
          descripcion="Eco-lodge con vistas a los nevados del Valle Sagrado: jardines, huerto orgánico, caminatas guiadas y traslado al aeropuerto.",
          latitud=-13.3050, longitud=-72.1170, admiteMascotas=True, admiteNinos=True, aptoDiscapacidad=False,
          taxiAdmiteMascotas=True, taxiAdmiteNinos=True, taxiAptoDiscapacidad=False, taxiMontoMinimo=350.0),
]

TIPOS = [  # tipo, imagen, area, adultos, ninos, precios segun nivel del hotel
    ("Simple", "room_simple", 18, 1, 0),
    ("Simple", "room_simple", 20, 2, 0),
    ("Doble Superior", "room_doble_superior", 28, 2, 1),
    ("Doble Superior", "room_doble_superior", 30, 2, 2),
    ("Suite Imperial", "room_suite_imperial", 48, 3, 2),
    ("Suite Imperial", "room_suite_imperial", 55, 4, 2),
]
BASE_PRECIO = {"Simple": 1.0, "Doble Superior": 1.7, "Suite Imperial": 3.2}

# hotel_id, prefijo del numero (el numero es el id del documento: debe ser unico entre TODOS los hoteles), precio de una Simple
hoteles_con_habitaciones = [(2, "CA", 190), (5, "MB", 240), (7, "LT", 210), (8, "PB", 260), (11, "PI", 420), (12, "MA", 230)]

habitaciones = []
for hid, pref, simple in hoteles_con_habitaciones:
    for i, (tipo, img, area, ad, ni) in enumerate(TIPOS):
        habitaciones.append({
            "numero": "%s-%d%02d" % (pref, 1 + i // 2, 1 + i % 2), "tipo": tipo, "estado": "available",
            "precioNoche": float(round(simple * BASE_PRECIO[tipo] / 10) * 10), "adultos": ad, "ninos": ni, "area": area,
            "hotelId": hid, "imagen": img, "imagenUrl": BASE + img + ".jpg", "actualizadoEn": 1794945000000})

seed = {"asignarHotelId": 1, "imagenPorTipo": {"simple": "room_simple", "doble": "room_doble_superior", "suite": "room_suite_imperial"},
        "baseImagenes": BASE, "hoteles": hoteles, "habitaciones": habitaciones}
with open("seed.json", "w", encoding="utf-8") as f:
    json.dump(seed, f, ensure_ascii=False, indent=1)
print("hoteles:", len(hoteles), "habitaciones nuevas:", len(habitaciones))
