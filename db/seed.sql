-- Datos de prueba (DML) para desarrollo local.
-- Correr después de schema.sql. Es idempotente (ON DUPLICATE KEY UPDATE).

USE hotelgo_taxi;

-- ---------------------------------------------------------------------
-- 1. Taxistas registrados en el sistema
-- Nota: Contraseña de prueba para los taxistas: Taxista123!
-- Hash BCrypt real verificado: $2a$10$01zByn1z9bjSiRT3eYSUbejN957OK/gX0D.lsmRjVYKCzlR5AN.s6
-- ---------------------------------------------------------------------
INSERT INTO taxistas
    (nombres, apellidos, tipo_documento, numero_documento, fecha_nacimiento,
     correo_electronico, password_hash, telefono, domicilio, foto_url,
     placa_auto, marca_auto, modelo_auto, color_auto, foto_auto_url, estado)
VALUES
    ('Carlos', 'Quispe Mamani', 'DNI', '72845190', '1990-05-12',
     'carlos.quispe@gmail.com', '$2a$10$01zByn1z9bjSiRT3eYSUbejN957OK/gX0D.lsmRjVYKCzlR5AN.s6', '+51987654321', 'Av. Los Álamos 123, Cusco',
     'https://example.com/fotos/carlos.jpg', 'V2C-452', 'Toyota', 'Corolla', 'Blanco', 'https://example.com/fotos/auto1.jpg', 'HABILITADO'),

    ('Rosa', 'Huamán Ccahuana', 'DNI', '70123456', '1985-11-03',
     'rosa.huaman@gmail.com', '$2a$10$01zByn1z9bjSiRT3eYSUbejN957OK/gX0D.lsmRjVYKCzlR5AN.s6', '+51976543210', 'Jr. Las Begonias 456, Cusco',
     'https://example.com/fotos/rosa.jpg', 'T4X-101', 'Hyundai', 'Elantra', 'Gris', 'https://example.com/fotos/auto2.jpg', 'HABILITADO'),

    ('Miguel', 'Torres Fernández', 'CARNET_EXTRANJERIA', 'CE-998877', '1993-02-20',
     'miguel.torres@gmail.com', '$2a$10$01zByn1z9bjSiRT3eYSUbejN957OK/gX0D.lsmRjVYKCzlR5AN.s6', '+51965432109', 'Calle Saphi 789, Cusco',
     NULL, 'ABC-999', 'Kia', 'Rio', 'Negro', NULL, 'PENDIENTE')
ON DUPLICATE KEY UPDATE
    marca_auto = VALUES(marca_auto),
    modelo_auto = VALUES(modelo_auto),
    color_auto = VALUES(color_auto),
    placa_auto = VALUES(placa_auto),
    estado = VALUES(estado);

-- ---------------------------------------------------------------------
-- 2. Cuentas de Acceso (usuarios)
-- Permite iniciar sesión tanto a Superadministradores como a Conductores.
-- Claves de ejemplo:
--   - Superadmin: superadmin@hotelgo.com  |  Clave: Admin123!
--   - Conductores: carlos.quispe@gmail.com, etc.  |  Clave: Taxista123!
-- ---------------------------------------------------------------------
INSERT INTO usuarios
    (nombres, apellidos, correo, telefono, password_hash, rol, taxista_id, activo)
VALUES
    -- Cuenta Superadministrador (Clave: Admin123!)
    ('Super', 'Administrador', 'superadmin@hotelgo.com', '+51987000000',
     '$2a$10$bByj.BBt7LqKnrt4FAElluaqdyuuGFuv6XnG2hP4KVWaYZRG4Dscq', 'SUPERADMIN', NULL, 1),

    -- Cuentas de Conductores vinculadas a su ID de taxista (Clave: Taxista123!)
    ('Carlos', 'Quispe Mamani', 'carlos.quispe@gmail.com', '+51987654321',
     '$2a$10$01zByn1z9bjSiRT3eYSUbejN957OK/gX0D.lsmRjVYKCzlR5AN.s6', 'TAXISTA', 1, 1),

    ('Rosa', 'Huamán Ccahuana', 'rosa.huaman@gmail.com', '+51976543210',
     '$2a$10$01zByn1z9bjSiRT3eYSUbejN957OK/gX0D.lsmRjVYKCzlR5AN.s6', 'TAXISTA', 2, 1),

    ('Miguel', 'Torres Fernández', 'miguel.torres@gmail.com', '+51965432109',
     '$2a$10$01zByn1z9bjSiRT3eYSUbejN957OK/gX0D.lsmRjVYKCzlR5AN.s6', 'TAXISTA', 3, 1)
ON DUPLICATE KEY UPDATE
    nombres = VALUES(nombres),
    apellidos = VALUES(apellidos),
    telefono = VALUES(telefono),
    activo = VALUES(activo);

-- ---------------------------------------------------------------------
-- 3. Calificaciones de ejemplo
-- ---------------------------------------------------------------------
INSERT INTO calificaciones (taxista_id, puntuacion, comentario, referencia_servicio)
SELECT * FROM (
    SELECT 1 AS taxista_id, 5 AS puntuacion, 'Muy puntual y amable' AS comentario, 'reserva_9001' AS referencia_servicio
    UNION ALL
    SELECT 1, 4, 'Buen viaje, auto limpio', 'reserva_9014'
    UNION ALL
    SELECT 2, 5, 'Excelente servicio', 'reserva_9022'
) AS tmp
WHERE NOT EXISTS (
    SELECT 1 FROM calificaciones c WHERE c.referencia_servicio = tmp.referencia_servicio
);

-- ---------------------------------------------------------------------
-- 4. Servicios de taxi de ejemplo
-- ---------------------------------------------------------------------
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
     NOW() - INTERVAL 1 DAY - INTERVAL 40 MINUTE, NOW() - INTERVAL 1 DAY - INTERVAL 35 MINUTE, NOW() - INTERVAL 1 DAY)
ON DUPLICATE KEY UPDATE
    estado = VALUES(estado);

-- ---------------------------------------------------------------------
-- 5. Hoteles aliados
-- ---------------------------------------------------------------------
INSERT INTO hoteles (nombre, direccion, telefono, estrellas, encargado, correo, estado)
VALUES
    ('Kuntur Wasi Boutique', 'Calle Palacio 123, Cusco', '084 223344', 4, 'Roberto Salas', 'reservas@kunturwasi.com', 'ACTIVO'),
    ('Tierra Viva Cusco',    'Calle Saphy 456, Cusco',   '084 556677', 4, NULL, NULL, 'ACTIVO')
ON DUPLICATE KEY UPDATE
    direccion = VALUES(direccion),
    telefono = VALUES(telefono),
    estado = VALUES(estado);

-- Asociar hotel_id en los servicios de ejemplo y crear cuenta ADMIN_HOTEL de prueba (Clave: Admin123!)
UPDATE servicios_taxi s
JOIN hoteles h ON LOWER(s.hotel_nombre) = LOWER(h.nombre)
SET s.hotel_id = h.id
WHERE s.hotel_id IS NULL;

INSERT INTO usuarios
    (nombres, apellidos, correo, telefono, password_hash, rol, taxista_id, hotel_id, activo)
SELECT 'Roberto', 'Salas', 'reservas@kunturwasi.com', '084 223344',
       '$2a$10$bByj.BBt7LqKnrt4FAElluaqdyuuGFuv6XnG2hP4KVWaYZRG4Dscq', 'ADMIN_HOTEL', NULL, h.id, 1
FROM hoteles h
WHERE h.nombre = 'Kuntur Wasi Boutique'
ON DUPLICATE KEY UPDATE
    rol = VALUES(rol),
    hotel_id = VALUES(hotel_id),
    activo = VALUES(activo);
