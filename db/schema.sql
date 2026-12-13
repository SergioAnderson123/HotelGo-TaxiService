-- HotelGo — Sistema de Gestión de Taxistas
-- Esquema (DDL) alineado con las entidades JPA del proyecto (Fases 0, 1 y 2).
--
-- Nota: este script es idempotente. Se puede ejecutar tanto en una base de
-- datos limpia como sobre una base existente (agrega las columnas nuevas de
-- las Fases 1 y 2 si aún no existían).

CREATE DATABASE IF NOT EXISTS hotelgo_taxi
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE hotelgo_taxi;

-- ---------------------------------------------------------------------
-- 1. Tabla: taxistas
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS taxistas (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    firebase_uid       VARCHAR(128)  NULL UNIQUE, -- UID único generado por Firebase Authentication
    nombres            VARCHAR(150)  NOT NULL,
    apellidos          VARCHAR(150)  NOT NULL,
    tipo_documento     VARCHAR(30)   NOT NULL,    -- DNI | PASAPORTE | CARNET_EXTRANJERIA
    numero_documento   VARCHAR(20)   NOT NULL UNIQUE,
    fecha_nacimiento   DATE          NOT NULL,
    correo_electronico VARCHAR(150)  NOT NULL UNIQUE,
    password_hash      VARCHAR(255)  NULL,        -- Hash BCrypt de la contraseña del conductor
    telefono           VARCHAR(20)   NOT NULL,
    domicilio          VARCHAR(255)  NOT NULL,
    foto_url           MEDIUMTEXT,                -- URL o imagen en base64 (data URL) subida desde el registro web
    placa_auto         VARCHAR(15)   NOT NULL UNIQUE,
    marca_auto         VARCHAR(60)   NULL,        -- Marca del vehículo (ej. Toyota)
    modelo_auto        VARCHAR(60)   NULL,        -- Modelo del vehículo (ej. Corolla)
    color_auto         VARCHAR(40)   NULL,        -- Color del vehículo (ej. Blanco)
    foto_auto_url      MEDIUMTEXT,                -- URL o imagen en base64 (data URL) del vehículo
    estado             VARCHAR(20)   NOT NULL DEFAULT 'PENDIENTE', -- PENDIENTE | HABILITADO | DESHABILITADO
    fecha_registro     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_taxistas_estado (estado)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------
-- 2. Tabla: calificaciones
-- Una fila por cada calificación que un huésped deja al taxista al
-- finalizar su servicio.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS calificaciones (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    taxista_id           BIGINT       NOT NULL,
    puntuacion           TINYINT      NOT NULL,
    comentario           VARCHAR(500),
    referencia_servicio  VARCHAR(100),
    fecha                DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_calificaciones_taxista (taxista_id),

    CONSTRAINT fk_calificacion_taxista
        FOREIGN KEY (taxista_id) REFERENCES taxistas(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_puntuacion_rango
        CHECK (puntuacion BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------
-- 3. Tabla: servicios_taxi
-- Servicio gratuito hotel -> aeropuerto solicitado desde la app móvil al
-- hacer checkout. Estados: SOLICITADO -> ASIGNADO -> EN_CAMINO -> EN_TRASLADO
-- -> FINALIZADO (o CANCELADO antes de que el taxista salga).
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS servicios_taxi (
    id                     BIGINT AUTO_INCREMENT PRIMARY KEY,
    codigo_reserva         VARCHAR(30)  NOT NULL,
    pasajero               VARCHAR(150) NOT NULL,
    hotel_id               BIGINT       NULL,     -- FK opcional al hotel aliado (tabla hoteles)
    hotel_nombre           VARCHAR(150) NOT NULL,
    hotel_direccion        VARCHAR(255) NOT NULL,
    origen_latitud         DOUBLE       NOT NULL,
    origen_longitud        DOUBLE       NOT NULL,
    aeropuerto             VARCHAR(150) NOT NULL,
    destino_latitud        DOUBLE,
    destino_longitud       DOUBLE,
    notas                  VARCHAR(500),
    taxista_id             BIGINT,
    estado                 VARCHAR(20)  NOT NULL DEFAULT 'SOLICITADO',
    codigo_qr              VARCHAR(20)  NOT NULL UNIQUE,
    cliente_uid            VARCHAR(128) NULL,     -- UID de Firebase del huésped dueño del viaje
    ubicacion_latitud      DOUBLE,
    ubicacion_longitud     DOUBLE,
    ubicacion_actualizada  DATETIME(6),
    fecha_solicitud        DATETIME(6)  NOT NULL,
    fecha_asignacion       DATETIME(6),
    fecha_finalizacion     DATETIME(6),

    INDEX idx_servicios_estado (estado),
    INDEX idx_servicios_taxista (taxista_id),
    INDEX idx_servicios_cliente_uid (cliente_uid),
    INDEX idx_servicios_hotel (hotel_id),

    CONSTRAINT fk_servicio_taxista
        FOREIGN KEY (taxista_id) REFERENCES taxistas(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------
-- 4. Tabla: usuarios
-- Cuentas de acceso al sistema: SUPERADMIN | ADMIN_HOTEL | TAXISTA.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS usuarios (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombres         VARCHAR(150) NOT NULL,
    apellidos       VARCHAR(150) NOT NULL,
    correo          VARCHAR(150) NOT NULL UNIQUE,
    telefono        VARCHAR(20),
    password_hash   VARCHAR(255) NOT NULL,
    rol             VARCHAR(20)  NOT NULL,          -- SUPERADMIN | ADMIN_HOTEL | TAXISTA
    taxista_id      BIGINT       NULL UNIQUE,
    hotel_id        BIGINT       NULL,
    activo          TINYINT(1)   NOT NULL DEFAULT 1,
    fecha_creacion  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_usuarios_rol (rol),
    INDEX idx_usuarios_hotel (hotel_id),

    CONSTRAINT fk_usuario_taxista
        FOREIGN KEY (taxista_id) REFERENCES taxistas(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_usuario_rol
        CHECK (rol IN ('SUPERADMIN', 'ADMIN_HOTEL', 'TAXISTA')),

    CONSTRAINT chk_usuario_rol_taxista
        CHECK ((rol = 'TAXISTA' AND taxista_id IS NOT NULL AND hotel_id IS NULL)
            OR (rol = 'ADMIN_HOTEL' AND taxista_id IS NULL)
            OR (rol = 'SUPERADMIN' AND taxista_id IS NULL AND hotel_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------
-- 5. Tabla: hoteles
-- Hoteles aliados que solicitan el servicio de taxi.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hoteles (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre          VARCHAR(150) NOT NULL UNIQUE,
    direccion       VARCHAR(255) NOT NULL,
    telefono        VARCHAR(20)  NOT NULL,
    estrellas       INT          NOT NULL,
    encargado       VARCHAR(150),
    correo          VARCHAR(150),
    estado          VARCHAR(20)  NOT NULL DEFAULT 'EN_REVISION',
    fecha_registro  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_hotel_estrellas CHECK (estrellas BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------
-- 6. Tabla: configuracion
-- Parámetros operativos del servicio de taxi.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS configuracion (
    id                              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tarifa_base                     DECIMAL(38, 2),
    costo_por_kilometro             DECIMAL(38, 2),
    costo_por_minuto                DECIMAL(38, 2),
    tarifa_minima                   DECIMAL(38, 2),
    recargo_nocturno_porcentaje     INT,
    comision_plataforma_porcentaje  INT,
    zona_cusco_centro               BIT(1),
    zona_valle_sagrado              BIT(1),
    zona_aeropuerto                 BIT(1),
    alertas_correo                  BIT(1),
    alertas_sms                     BIT(1),
    notificaciones_push             BIT(1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------
-- 7. Tablas: Spring Session (Persistencia JDBC en MySQL)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS SPRING_SESSION (
    PRIMARY_ID            CHAR(36) NOT NULL,
    SESSION_ID            CHAR(36) NOT NULL,
    CREATION_TIME         BIGINT   NOT NULL,
    LAST_ACCESS_TIME      BIGINT   NOT NULL,
    MAX_INACTIVE_INTERVAL INT      NOT NULL,
    EXPIRY_TIME           BIGINT   NOT NULL,
    PRINCIPAL_NAME        VARCHAR(100),
    CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID),
    UNIQUE INDEX SPRING_SESSION_IX1 (SESSION_ID),
    INDEX SPRING_SESSION_IX2 (EXPIRY_TIME),
    INDEX SPRING_SESSION_IX3 (PRINCIPAL_NAME)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE TABLE IF NOT EXISTS SPRING_SESSION_ATTRIBUTES (
    SESSION_PRIMARY_ID CHAR(36)     NOT NULL,
    ATTRIBUTE_NAME     VARCHAR(200) NOT NULL,
    ATTRIBUTE_BYTES    BLOB         NOT NULL,
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME),
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID)
        REFERENCES SPRING_SESSION(PRIMARY_ID) ON DELETE CASCADE
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

-- ---------------------------------------------------------------------
-- 8. Migración idempotente para bases de datos ya creadas antes de Fase 1 / Fase 2
-- ---------------------------------------------------------------------
SET @db := DATABASE();

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'taxistas' AND COLUMN_NAME = 'marca_auto'),
    'SELECT 1',
    'ALTER TABLE taxistas ADD COLUMN marca_auto VARCHAR(60) NULL AFTER placa_auto'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'taxistas' AND COLUMN_NAME = 'modelo_auto'),
    'SELECT 1',
    'ALTER TABLE taxistas ADD COLUMN modelo_auto VARCHAR(60) NULL AFTER marca_auto'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'taxistas' AND COLUMN_NAME = 'color_auto'),
    'SELECT 1',
    'ALTER TABLE taxistas ADD COLUMN color_auto VARCHAR(40) NULL AFTER modelo_auto'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'cliente_uid'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN cliente_uid VARCHAR(128) NULL AFTER codigo_qr'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'hotel_id'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN hotel_id BIGINT NULL AFTER pasajero'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'hotel_id'),
    'SELECT 1',
    'ALTER TABLE usuarios ADD COLUMN hotel_id BIGINT NULL AFTER taxista_id'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Traslados de ida y vuelta, requisitos del pasajero y capacidades del vehículo
SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'taxistas' AND COLUMN_NAME = 'capacidad_pasajeros'),
    'SELECT 1',
    'ALTER TABLE taxistas ADD COLUMN capacidad_pasajeros INT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'taxistas' AND COLUMN_NAME = 'acepta_ninos'),
    'SELECT 1',
    'ALTER TABLE taxistas ADD COLUMN acepta_ninos BIT(1) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'taxistas' AND COLUMN_NAME = 'acepta_mascotas'),
    'SELECT 1',
    'ALTER TABLE taxistas ADD COLUMN acepta_mascotas BIT(1) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'taxistas' AND COLUMN_NAME = 'vehiculo_accesible'),
    'SELECT 1',
    'ALTER TABLE taxistas ADD COLUMN vehiculo_accesible BIT(1) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'sentido'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN sentido VARCHAR(20) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'cantidad_pasajeros'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN cantidad_pasajeros INT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'cantidad_ninos'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN cantidad_ninos INT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'cantidad_mascotas'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN cantidad_mascotas INT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'requiere_accesible'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN requiere_accesible BIT(1) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'fecha_hora_programada'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN fecha_hora_programada VARCHAR(40) NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'servicios_taxi' AND COLUMN_NAME = 'pasajero_foto_url'),
    'SELECT 1',
    'ALTER TABLE servicios_taxi ADD COLUMN pasajero_foto_url MEDIUMTEXT NULL'
));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
