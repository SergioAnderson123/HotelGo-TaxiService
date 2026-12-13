package com.hotelgo.taxiservice.viaje.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hotelgo.taxiservice.common.FechaLimaSerializer;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import com.hotelgo.taxiservice.viaje.EstadoViaje;
import com.hotelgo.taxiservice.viaje.SentidoViaje;
import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;

import java.time.LocalDateTime;

/**
 * Estado del servicio de taxi. {@code codigoQr} solo se incluye en la respuesta al
 * hotel que lo solicitó: si se expusiera en los listados, el taxista podría finalizar
 * el servicio sin escanear el QR del cliente.
 */
@Data
public class ViajeResponse {
    private Long id;
    private String codigoReserva;
    private String pasajero;
    private Long hotelId;
    private String hotelNombre;
    private String hotelDireccion;
    private Double origenLatitud;
    private Double origenLongitud;
    private String aeropuerto;
    private Double destinoLatitud;
    private Double destinoLongitud;
    private String notas;
    private SentidoViaje sentido;
    private Integer cantidadPasajeros;
    private Integer cantidadNinos;
    private Integer cantidadMascotas;
    private Boolean requiereAccesible;
    private String fechaHoraProgramada;
    private String pasajeroFotoUrl;
    private EstadoViaje estado;

    /** Datos del taxista asignado (null mientras está SOLICITADO). */
    private TaxistaResponse conductor;

    /** Última ubicación del taxista (null si aún no reportó). */
    private Ubicacion ubicacion;

    // Guardadas en UTC; se entregan en hora de Lima con su desfase (ver ZonaHoraria)
    @JsonSerialize(using = FechaLimaSerializer.class)
    private LocalDateTime fechaSolicitud;
    @JsonSerialize(using = FechaLimaSerializer.class)
    private LocalDateTime fechaAsignacion;
    @JsonSerialize(using = FechaLimaSerializer.class)
    private LocalDateTime fechaFinalizacion;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String codigoQr;

    @Data
    public static class Ubicacion {
        private final Double latitud;
        private final Double longitud;
        @JsonSerialize(using = FechaLimaSerializer.class)
        private final LocalDateTime actualizada;
    }
}
