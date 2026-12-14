# -*- coding: utf-8 -*-
"""Hoteles nuevos de la demo: nombres reales de hoteles del Peru; descripciones y tarifas son referenciales (datos de demostracion)."""
H = []
def h(id, slug, nombre, ciudad, depto, direccion, lat, lon, simple, cadena, desc, queries, masc=True, nin=True, disc=True, tel="", estrellas=4.6):
    H.append(dict(id=id, slug=slug, nombre=nombre, ciudad=ciudad, depto=depto, direccion=direccion, lat=lat, lon=lon, simple=simple,
                  cadena=cadena, desc=desc, queries=queries, masc=masc, nin=nin, disc=disc, tel=tel, estrellas=estrellas))
h(10, "belmond_monasterio", "Belmond Hotel Monasterio", "Cusco", "Cusco", "Calle Palacios 136, Cusco", -13.5164, -71.9786, 1400, "Belmond",
  "Monasterio del siglo XVI convertido en hotel de lujo: claustro de piedra, capilla, tratamiento de oxígeno en las habitaciones y cocina andina de autor.",
  ["Belmond Hotel Monasterio", "Hotel Monasterio Cusco"], masc=False, tel="+51 84 604 000", estrellas=4.9)
h(11, "inkaterra_mapi", "Inkaterra Machu Picchu Pueblo", "Aguas Calientes", "Cusco", "Av. Pachacútec s/n, Machu Picchu Pueblo", -13.1559, -72.5276, 1500, "Inkaterra",
  "Casitas de piedra entre jardines de orquídeas y bosque nublado, a pocos minutos de la ciudadela de Machu Picchu. Caminatas de observación de aves incluidas.",
  ["Inkaterra Machu Picchu Pueblo Hotel"], masc=False, tel="+51 84 211 122", estrellas=4.9)
h(12, "inkaterra_hacienda", "Inkaterra Hacienda Urubamba", "Urubamba", "Cusco", "Fundo Huincho Lote A-5, Urubamba", -13.3158, -72.1175, 900, "Inkaterra",
  "Hacienda en el Valle Sagrado con casitas privadas, huerto orgánico, spa y excursiones a Ollantaytambo y Moray.",
  ["Inkaterra Hacienda Urubamba", "Hacienda Urubamba Peru hotel"], tel="+51 84 201 000", estrellas=4.8)
h(13, "inkaterra_amazonica", "Inkaterra Reserva Amazónica", "Puerto Maldonado", "Madre de Dios", "Río Madre de Dios, Puerto Maldonado", -12.8486, -69.2956, 1100, "Inkaterra",
  "Lodge en plena selva baja a orillas del río Madre de Dios: cabañas con techos de palma, canopy y safaris nocturnos.",
  ["Inkaterra Reserva Amazonica", "Puerto Maldonado lodge Madre de Dios"], masc=False, disc=False, tel="+51 82 572 000", estrellas=4.8)
h(14, "libertador_arequipa", "Libertador Arequipa", "Arequipa", "Arequipa", "Plaza Simón Bolívar s/n, Selva Alegre, Arequipa", -16.3897, -71.5392, 420, "Libertador",
  "Hotel clásico con jardines y piscina en Selva Alegre, con vista al volcán Misti y a 10 minutos del Centro Histórico.",
  ["Libertador Arequipa hotel", "Hotel Libertador Arequipa"], tel="+51 54 215 110", estrellas=4.6)
h(15, "country_club_lima", "Country Club Lima Hotel", "Lima", "Lima", "Los Eucaliptos 590, San Isidro, Lima", -12.0976, -77.0391, 800, "Country Club",
  "Hotel histórico de 1927 en San Isidro, rodeado de jardines y olivares, con salones, spa y servicio de mayordomía.",
  ["Country Club Lima Hotel", "Country Club Hotel San Isidro"], masc=False, tel="+51 1 611 9000", estrellas=4.8)
h(16, "hotel_b_barranco", "Hotel B", "Lima", "Lima", "Sáenz Peña 204, Barranco, Lima", -12.1415, -77.0229, 700, "Relais & Châteaux",
  "Casona de principios del siglo XX en Barranco, a pasos del Puente de los Suspiros: galería de arte, biblioteca y terraza.",
  ["Hotel B Barranco Lima", "Hotel B Lima"], masc=False, tel="+51 1 206 0800", estrellas=4.8)
h(17, "jw_marriott_lima", "JW Marriott Hotel Lima", "Lima", "Lima", "Malecón de la Reserva 615, Miraflores, Lima", -12.1316, -77.0297, 850, "Marriott",
  "Torre frente al Océano Pacífico en el Malecón de Miraflores: centro comercial Larcomar, spa, piscina y gimnasio.",
  ["JW Marriott Hotel Lima", "JW Marriott Lima Miraflores"], tel="+51 1 217 7000", estrellas=4.7)
h(18, "gran_hotel_bolivar", "Gran Hotel Bolívar", "Lima", "Lima", "Jr. de la Unión 958, Cercado de Lima", -12.0518, -77.0348, 260, "Gran Hotel",
  "Hotel emblemático de 1924 en la Plaza San Martín, famoso por su pisco sour y su cúpula de vitral, en el centro histórico de Lima.",
  ["Gran Hotel Bolivar Lima", "Hotel Bolivar Lima"], tel="+51 1 619 7171", estrellas=4.2)
h(19, "costa_sol_trujillo", "Costa del Sol Wyndham Trujillo", "Trujillo", "La Libertad", "Av. Larco 1175, Víctor Larco, Trujillo", -8.1339, -79.0385, 290, "Wyndham",
  "Hotel junto al Parque Mansiche con piscina, casino y desayuno buffet, ideal para visitar Chan Chan y Huanchaco.",
  ["Costa del Sol Trujillo hotel", "Hotel Costa del Sol Trujillo"], tel="+51 44 232 2020", estrellas=4.3)
h(20, "costa_sol_chiclayo", "Costa del Sol Wyndham Chiclayo", "Chiclayo", "Lambayeque", "Av. Balta 399, Chiclayo", -6.7701, -79.8397, 260, "Wyndham",
  "Hotel céntrico para conocer el Museo Tumbas Reales de Sipán y las pirámides de Túcume; piscina y restaurante de cocina norteña.",
  ["Costa del Sol Chiclayo hotel", "Hotel Costa del Sol Chiclayo"], tel="+51 74 227 272", estrellas=4.2)
h(21, "costa_sol_cajamarca", "Costa del Sol Wyndham Cajamarca", "Cajamarca", "Cajamarca", "Jr. El Inca 1098, Cajamarca", -7.1625, -78.5098, 270, "Wyndham",
  "Casona cajamarquina a una cuadra de la Plaza de Armas, con patio interior, spa de aguas termales y vista a los Baños del Inca.",
  ["Costa del Sol Cajamarca hotel", "Hotel Costa del Sol Cajamarca"], tel="+51 76 363 000", estrellas=4.3)
h(22, "andino_club_huaraz", "Andino Club Hotel", "Huaraz", "Áncash", "Pedro Cochachín 357, Huaraz", -9.5287, -77.5287, 230, "Andino",
  "Hotel de montaña con vista a la Cordillera Blanca, chimenea, sauna y desayuno andino; punto de partida a Laguna 69 y al Huascarán.",
  ["Andino Club Hotel Huaraz", "Hotel Huaraz Cordillera Blanca"], tel="+51 43 421 662", estrellas=4.4)
h(23, "rio_cumbaza", "Río Cumbaza Hotel", "Tarapoto", "San Martín", "Jr. Ernesto Rojas 1000, Tarapoto", -6.4863, -76.3637, 240, "Río Cumbaza",
  "Hotel de selva alta con piscina rodeada de vegetación, a minutos de las cataratas de Ahuashiyacu y del lago Sauce.",
  ["Rio Cumbaza hotel Tarapoto", "Tarapoto hotel San Martin"], tel="+51 42 524 000", estrellas=4.3)
h(24, "gran_hotel_tacna", "Gran Hotel Tacna", "Tacna", "Tacna", "Av. Bolognesi 300, Tacna", -18.0087, -70.2522, 210, "Gran Hotel",
  "Hotel tradicional frente al Parque Locumba, con piscina y casino, a 20 minutos de la frontera con Chile.",
  ["Gran Hotel Tacna", "Hotel Tacna Peru"], tel="+51 52 424 193", estrellas=4.1)
h(25, "presidente_huancayo", "Hotel Presidente Huancayo", "Huancayo", "Junín", "Calle Real 1138, Huancayo", -12.0678, -75.2090, 200, "Presidente",
  "Hotel céntrico en el Valle del Mantaro, a pasos de la Plaza Constitución; punto de partida del Tren Macho y de la feria dominical.",
  ["Hotel Presidente Huancayo", "Huancayo hotel Peru"], tel="+51 64 231 275", estrellas=4.1)
h(26, "las_dunas_ica", "Las Dunas Hotel & Resort", "Ica", "Ica", "Av. La Angostura 400, Ica", -14.0189, -75.7517, 430, "Las Dunas",
  "Resort entre dunas con piscina, campo de golf, paseos en tubulares y sandboard; a 10 minutos de la laguna de Huacachina.",
  ["Las Dunas Hotel Ica", "Las Dunas Ica resort"], tel="+51 56 256 224", estrellas=4.5)
h(27, "casa_vieja_chachapoyas", "Casa Vieja Chachapoyas", "Chachapoyas", "Amazonas", "Jr. Chincha Alta 569, Chachapoyas", -6.2298, -77.8719, 180, "Casa Vieja",
  "Casona colonial con patio de flores en el centro de Chachapoyas; base para visitar Kuélap, la catarata de Gocta y los sarcófagos de Karajía.",
  ["Casa Vieja Chachapoyas", "Chachapoyas hotel Amazonas Peru"], tel="+51 41 477 353", estrellas=4.4)
