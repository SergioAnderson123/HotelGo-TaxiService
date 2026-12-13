package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.taxista.Taxista;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Servicio de taxi gratuito hotel → aeropuerto, solicitado desde la app móvil al
 * hacer checkout. Se guarda en la tabla {@code servicios_taxi}: la tabla anterior
 * {@code viajes} tenía el taxista obligatorio y un ENUM de MySQL con otros estados,
 * y ddl-auto=update no altera columnas existentes.
 */
@Entity
@Table(name = "servicios_taxi")
@Getter
@Setter
public class Viaje {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Código de la reserva en la app móvil (ej. HG-12345). */
    @Column(nullable = false, length = 30)
    private String codigoReserva;

    @Column(nullable = false, length = 150)
    private String pasajero;

    // Origen: el hotel
    @Column(name = "hotel_id")
    private Long hotelId;

    @Column(nullable = false, length = 150)
    private String hotelNombre;

    @Column(nullable = false)
    private String hotelDireccion;

    @Column(nullable = false)
    private Double origenLatitud;

    @Column(nullable = false)
    private Double origenLongitud;

    // Destino: el aeropuerto que eligió el cliente
    @Column(nullable = false, length = 150)
    private String aeropuerto;

    private Double destinoLatitud;
    private Double destinoLongitud;

    @Column(length = 500)
    private String notas;

    // Columnas nuevas, todas opcionales: ddl-auto=update las agrega sin tocar las filas existentes.
    /** Null en los servicios anteriores: se tratan como HOTEL_AEROPUERTO. */
    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(20)")
    private SentidoViaje sentido;

    private Integer cantidadPasajeros;
    private Integer cantidadNinos;
    private Integer cantidadMascotas;
    private Boolean requiereAccesible;

    @Column(length = 40)
    private String fechaHoraProgramada;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String pasajeroFotoUrl;

    /** Null mientras el servicio está SOLICITADO. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxista_id")
    private Taxista conductor;

    // VARCHAR explícito: Hibernate crearía un ENUM de MySQL que luego no se puede ampliar con ddl-auto
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(20)")
    private EstadoViaje estado = EstadoViaje.SOLICITADO;

    /** Código que el hotel envía al cliente; el taxista lo escanea para registrar FINALIZADO. */
    @Column(nullable = false, unique = true, length = 20)
    private String codigoQr;

    /** UID de Firebase del huesped que pidio el taxi; solo el (y el staff) puede ver y cancelar este servicio. */
    @Column(length = 128)
    private String clienteUid;

    // Última ubicación reportada por el taxista durante el servicio
    private Double ubicacionLatitud;
    private Double ubicacionLongitud;
    private LocalDateTime ubicacionActualizada;

    @Column(nullable = false)
    private LocalDateTime fechaSolicitud = LocalDateTime.now();

    private LocalDateTime fechaAsignacion;
    private LocalDateTime fechaFinalizacion;

    public SentidoViaje sentidoEfectivo() {
        return sentido != null ? sentido : SentidoViaje.HOTEL_AEROPUERTO;
    }
}
