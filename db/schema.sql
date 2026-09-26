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
    nombres           VARCHAR(150)  NOT NULL,
    apellidos         VARCHAR(150)  NOT NULL,
    tipo_documento    VARCHAR(30)   NOT NULL,   -- DNI | PASAPORTE | CARNET_EXTRANJERIA
    numero_documento  VARCHAR(20)   NOT NULL UNIQUE,
    fecha_nacimiento  DATE          NOT NULL,
    correo_electronico VARCHAR(150) NOT NULL UNIQUE,
    telefono          VARCHAR(20)   NOT NULL,
    domicilio         VARCHAR(255)  NOT NULL,
    foto_url          VARCHAR(500),
    placa_auto        VARCHAR(15)   NOT NULL UNIQUE,
    foto_auto_url     VARCHAR(500),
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
