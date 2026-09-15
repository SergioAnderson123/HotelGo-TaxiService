package com.hotelgo.taxiservice.viaje.dto;

import com.hotelgo.taxiservice.viaje.EstadoViaje;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ViajeResponse {
    private Long id;
    private LocalDateTime fecha;
    private String conductorNombres;
    private String conductorApellidos;
    private String pasajero;
    private String origen;
    private String destino;
    private Double distanciaKm;
    private Integer duracionMinutos;
    private BigDecimal tarifa;
    private EstadoViaje estado;
}
