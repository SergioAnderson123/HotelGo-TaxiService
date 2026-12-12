package com.hotelgo.taxiservice.taxista.dto;

import com.hotelgo.taxiservice.taxista.Calificacion;

import java.time.LocalDateTime;

/** Calificación recibida por un taxista, tal como la ve él (o el Superadmin) en su historial. */
public record CalificacionResponse(Long id, Integer puntuacion, String comentario,
                                   LocalDateTime fecha, String referenciaServicio) {

    public static CalificacionResponse desde(Calificacion c) {
        return new CalificacionResponse(c.getId(), c.getPuntuacion(), c.getComentario(),
                c.getFecha(), c.getReferenciaServicio());
    }
}
