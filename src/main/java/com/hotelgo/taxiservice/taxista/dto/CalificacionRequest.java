package com.hotelgo.taxiservice.taxista.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** Calificación que la app móvil envía cuando el cliente evalúa al taxista. */
@Getter
@Setter
public class CalificacionRequest {

    @NotNull
    @Min(1)
    @Max(5)
    private Integer puntuacion;

    private String comentario;

    private String referenciaServicio;
}
