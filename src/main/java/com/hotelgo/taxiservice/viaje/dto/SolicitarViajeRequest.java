package com.hotelgo.taxiservice.viaje.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Lo envía la app móvil cuando el cliente pide el taxi gratuito al hacer checkout. */
@Getter
@Setter
public class SolicitarViajeRequest {

    @NotBlank
    @Size(max = 30)
    private String codigoReserva;

    @NotBlank
    @Size(max = 150)
    private String pasajero;

    /** ID opcional del hotel aliado en la tabla hoteles. Si no se envía, el servidor intenta asociarlo por nombre. */
    private Long hotelId;

    @NotBlank
    @Size(max = 150)
    private String hotelNombre;

    @NotBlank
    private String hotelDireccion;

    @NotNull
    @DecimalMin("-90") @DecimalMax("90")
    private Double origenLatitud;

    @NotNull
    @DecimalMin("-180") @DecimalMax("180")
    private Double origenLongitud;

    @NotBlank
    @Size(max = 150)
    private String aeropuerto;

    @DecimalMin("-90") @DecimalMax("90")
    private Double destinoLatitud;

    @DecimalMin("-180") @DecimalMax("180")
    private Double destinoLongitud;

    @Size(max = 500)
    private String notas;

    /** Hora programada del traslado, ISO local (p. ej. 2026-11-23T04:11). La app la manda y el taxista la ve. */
    @Size(max = 40)
    private String fechaHoraProgramada;

    @Min(1) @Max(30)
    private Integer cantidadPasajeros;

    @Min(0) @Max(30)
    private Integer cantidadNinos;

    @Min(0) @Max(30)
    private Integer cantidadMascotas;

    /** Foto del huésped (solo se guarda si es una URL https). */
    @Size(max = 500)
    private String pasajeroFotoUrl;
}
