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
