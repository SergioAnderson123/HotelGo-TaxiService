-- HotelGo — Sistema de Gestión de Taxistas
-- Esquema (DDL) generado a partir de las entidades JPA en
-- src/main/java/com/hotelgo/taxiservice/taxista/
--
-- Nota: en desarrollo local, Spring Boot crea estas tablas solo con correr
-- la app (spring.jpa.hibernate.ddl-auto=update en application.properties).
-- Este archivo es la versión "de referencia" para documentación/entrega y
-- para poder importarlo directo en MySQL Workbench u otra herramienta sin
-- tener que levantar el proyecto.

CREATE DATABASE IF NOT EXISTS hotelgo_taxi
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE hotelgo_taxi;

-- ---------------------------------------------------------------------
-- Tabla: taxistas
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS taxistas (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    firebase_uid      VARCHAR(128)  NULL UNIQUE, -- UID único generado por Firebase Authentication
    nombres           VARCHAR(150)  NOT NULL,
    apellidos         VARCHAR(150)  NOT NULL,
    tipo_documento    VARCHAR(30)   NOT NULL,   -- DNI | PASAPORTE | CARNET_EXTRANJERIA
    numero_documento  VARCHAR(20)   NOT NULL UNIQUE,
    fecha_nacimiento  DATE          NOT NULL,
    correo_electronico VARCHAR(150) NOT NULL UNIQUE,
    password_hash     VARCHAR(255)  NULL,       -- Hash BCrypt de la contraseña del conductor
    telefono          VARCHAR(20)   NOT NULL,
    domicilio         VARCHAR(255)  NOT NULL,
    foto_url          MEDIUMTEXT,               -- URL o imagen en base64 (data URL) subida desde el registro web
    placa_auto        VARCHAR(15)   NOT NULL UNIQUE,
    foto_auto_url     MEDIUMTEXT,               -- URL o imagen en base64 (data URL) del vehículo
    estado            VARCHAR(20)   NOT NULL DEFAULT 'PENDIENTE', -- PENDIENTE | HABILITADO | DESHABILITADO
    fecha_registro    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------
-- Tabla: calificaciones
-- Una fila por cada calificación que un cliente deja al taxista al
-- finalizar un servicio. La valoración promedio (que expone la API en
-- GET /api/taxistas/{id}) se calcula en tiempo real a partir de esta tabla,
-- no se guarda como columna aparte.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS calificaciones (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    taxista_id           BIGINT      NOT NULL,
    puntuacion           TINYINT     NOT NULL,
    comentario            VARCHAR(500),
    referencia_servicio  VARCHAR(100),
    fecha                DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_calificacion_taxista
        FOREIGN KEY (taxista_id) REFERENCES taxistas(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_puntuacion_rango
        CHECK (puntuacion BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_calificaciones_taxista ON calificaciones(taxista_id);
CREATE INDEX idx_taxistas_estado ON taxistas(estado);

-- ---------------------------------------------------------------------
-- Tabla: servicios_taxi
-- Servicio gratuito hotel -> aeropuerto que pide la app móvil al hacer
-- checkout. Estados: SOLICITADO -> ASIGNADO -> EN_CAMINO -> EN_TRASLADO
-- -> FINALIZADO (o CANCELADO antes de que el taxista salga).
-- taxista_id es NULL mientras está SOLICITADO. codigo_qr lo recibe el
-- hotel y el taxista lo escanea para registrar FINALIZADO.
-- (Reemplaza a la tabla "viajes", que tenía el taxista obligatorio y un
-- ENUM de MySQL con otros estados; esa tabla ya no se usa.)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS servicios_taxi (
    id                     BIGINT AUTO_INCREMENT PRIMARY KEY,
    codigo_reserva         VARCHAR(30)  NOT NULL,
    pasajero               VARCHAR(150) NOT NULL,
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
    ubicacion_latitud      DOUBLE,
    ubicacion_longitud     DOUBLE,
    ubicacion_actualizada  DATETIME(6),
    fecha_solicitud        DATETIME(6)  NOT NULL,
    fecha_asignacion       DATETIME(6),
    fecha_finalizacion     DATETIME(6),

    CONSTRAINT fk_servicio_taxista
        FOREIGN KEY (taxista_id) REFERENCES taxistas(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_servicios_estado ON servicios_taxi(estado);
CREATE INDEX idx_servicios_taxista ON servicios_taxi(taxista_id);

-- ---------------------------------------------------------------------
-- Tabla: usuarios
-- Cuentas de acceso al sistema. Dos tipos (rol): SUPERADMIN | TAXISTA.
-- Un usuario TAXISTA queda vinculado a su ficha en taxistas (taxista_id);
-- un SUPERADMIN no tiene taxista asociado (taxista_id NULL).
-- password_hash debe guardarse hasheado (p. ej. BCrypt), nunca en texto plano.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS usuarios (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombres         VARCHAR(150) NOT NULL,
    apellidos       VARCHAR(150) NOT NULL,
    correo          VARCHAR(150) NOT NULL UNIQUE,
    telefono        VARCHAR(20),
    password_hash   VARCHAR(255) NOT NULL,
    rol             VARCHAR(20)  NOT NULL,          -- SUPERADMIN | TAXISTA
    taxista_id      BIGINT       NULL UNIQUE,
    activo          TINYINT(1)   NOT NULL DEFAULT 1,
    fecha_creacion  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_usuario_taxista
        FOREIGN KEY (taxista_id) REFERENCES taxistas(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_usuario_rol
        CHECK (rol IN ('SUPERADMIN', 'TAXISTA')),

    CONSTRAINT chk_usuario_rol_taxista
        CHECK ((rol = 'TAXISTA' AND taxista_id IS NOT NULL)
            OR (rol = 'SUPERADMIN' AND taxista_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_usuarios_rol ON usuarios(rol);

-- ---------------------------------------------------------------------
-- Tabla: hoteles
-- Hoteles aliados que solicitan el servicio de taxi. Estados:
-- ACTIVO | EN_REVISION | SUSPENDIDO.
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
-- Tablas: Spring Session (Persistencia JDBC en MySQL)
-- Generadas automaticamente por Spring Session con la propiedad:
-- spring.session.jdbc.initialize-schema=always
-- Almacenan las sesiones activas en la BD para alta disponibilidad y
-- persistencia ante reinicios del servidor web.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS SPRING_SESSION (
    PRIMARY_ID CHAR(36) NOT NULL,
    SESSION_ID CHAR(36) NOT NULL,
    CREATION_TIME BIGINT NOT NULL,
    LAST_ACCESS_TIME BIGINT NOT NULL,
    MAX_INACTIVE_INTERVAL INT NOT NULL,
    EXPIRY_TIME BIGINT NOT NULL,
    PRINCIPAL_NAME VARCHAR(100),
    CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE UNIQUE INDEX SPRING_SESSION_IX1 ON SPRING_SESSION (SESSION_ID);
CREATE INDEX SPRING_SESSION_IX2 ON SPRING_SESSION (EXPIRY_TIME);
CREATE INDEX SPRING_SESSION_IX3 ON SPRING_SESSION (PRINCIPAL_NAME);

CREATE TABLE IF NOT EXISTS SPRING_SESSION_ATTRIBUTES (
    SESSION_PRIMARY_ID CHAR(36) NOT NULL,
    ATTRIBUTE_NAME VARCHAR(200) NOT NULL,
    ATTRIBUTE_BYTES BLOB NOT NULL,
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME),
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID) REFERENCES SPRING_SESSION(PRIMARY_ID) ON DELETE CASCADE
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

