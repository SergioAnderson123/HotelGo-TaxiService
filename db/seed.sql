-- Datos de prueba (DML) para desarrollo local.
-- Correr después de schema.sql.

USE hotelgo_taxi;

INSERT INTO taxistas
    (nombres, apellidos, tipo_documento, numero_documento, fecha_nacimiento,
     correo_electronico, telefono, domicilio, foto_url, placa_auto, foto_auto_url, estado)
VALUES
    ('Carlos', 'Quispe Mamani', 'DNI', '72845190', '1990-05-12',
     'carlos.quispe@gmail.com', '+51987654321', 'Av. Los Álamos 123, Cusco',
     'https://example.com/fotos/carlos.jpg', 'V2C-452', 'https://example.com/fotos/auto1.jpg', 'HABILITADO'),

    ('Rosa', 'Huamán Ccahuana', 'DNI', '70123456', '1985-11-03',
     'rosa.huaman@gmail.com', '+51976543210', 'Jr. Las Begonias 456, Cusco',
     'https://example.com/fotos/rosa.jpg', 'T4X-101', 'https://example.com/fotos/auto2.jpg', 'HABILITADO'),

    ('Miguel', 'Torres Fernández', 'CARNET_EXTRANJERIA', 'CE-998877', '1993-02-20',
     'miguel.torres@gmail.com', '+51965432109', 'Calle Saphi 789, Cusco',
     NULL, 'ABC-999', NULL, 'PENDIENTE');

INSERT INTO calificaciones (taxista_id, puntuacion, comentario, referencia_servicio)
VALUES
    (1, 5, 'Muy puntual y amable', 'reserva_9001'),
    (1, 4, 'Buen viaje, auto limpio', 'reserva_9014'),
    (2, 5, 'Excelente servicio', 'reserva_9022');

-- Servicios de taxi de ejemplo: uno esperando taxista, uno en curso con
-- ubicación y uno finalizado.
INSERT INTO servicios_taxi
    (codigo_reserva, pasajero, hotel_nombre, hotel_direccion, origen_latitud, origen_longitud,
     aeropuerto, destino_latitud, destino_longitud, taxista_id, estado, codigo_qr,
     ubicacion_latitud, ubicacion_longitud, ubicacion_actualizada,
     fecha_solicitud, fecha_asignacion, fecha_finalizacion)
VALUES
    ('HG-40042', 'Jorge Mendoza', 'Kuntur Wasi Boutique', 'Calle Palacio 123, Cusco', -13.5147, -71.9754,
     'Aeropuerto Internacional Alejandro Velasco Astete (CUZ)', -13.5357, -71.9388, NULL, 'SOLICITADO', 'TX-SEEDA001',
     NULL, NULL, NULL,
     NOW() - INTERVAL 5 MINUTE, NULL, NULL),

    ('HG-40014', 'Ana Castillo', 'Kuntur Wasi Boutique', 'Calle Palacio 123, Cusco', -13.5147, -71.9754,
     'Aeropuerto Internacional Alejandro Velasco Astete (CUZ)', -13.5357, -71.9388, 2, 'EN_CAMINO', 'TX-SEEDB002',
     -13.5212, -71.9690, NOW() - INTERVAL 1 MINUTE,
     NOW() - INTERVAL 20 MINUTE, NOW() - INTERVAL 15 MINUTE, NULL),

    ('HG-40021', 'Roberto Díaz', 'Tierra Viva Cusco', 'Calle Saphy 456, Cusco', -13.5160, -71.9780,
     'Aeropuerto Internacional Alejandro Velasco Astete (CUZ)', -13.5357, -71.9388, 1, 'FINALIZADO', 'TX-SEEDC003',
     -13.5355, -71.9391, NOW() - INTERVAL 1 DAY,
     NOW() - INTERVAL 1 DAY - INTERVAL 40 MINUTE, NOW() - INTERVAL 1 DAY - INTERVAL 35 MINUTE, NOW() - INTERVAL 1 DAY);


-- Usuarios: no se insertan aqui porque password_hash debe ser un hash BCrypt real.
-- El superadmin inicial lo crea la aplicacion al arrancar (AdminInitializer):
--   correo: superadmin@hotelgo.com  |  clave: Admin123! (configurable con ADMIN_EMAIL / ADMIN_PASSWORD)

-- Hoteles aliados (los mismos que aparecen en los servicios de ejemplo).
INSERT INTO hoteles (nombre, direccion, telefono, estrellas, encargado, correo, estado)
VALUES
    ('Kuntur Wasi Boutique', 'Calle Palacio 123, Cusco', '084 223344', 4, 'Roberto Salas', 'reservas@kunturwasi.com', 'ACTIVO'),
    ('Tierra Viva Cusco',    'Calle Saphy 456, Cusco',   '084 556677', 4, NULL, NULL, 'ACTIVO');
