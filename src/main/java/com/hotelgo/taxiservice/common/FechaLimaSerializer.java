package com.hotelgo.taxiservice.common;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Escribe una fecha guardada en UTC como hora de Lima con su desfase, p. ej. {@code 2026-11-17T18:44:42-05:00}.
 * Se usa con {@code @JsonSerialize(using = FechaLimaSerializer.class)} en los campos de fecha de las respuestas
 * (Jackson 3, el de Spring Boot 4: paquete {@code tools.jackson}).
 */
public class FechaLimaSerializer extends ValueSerializer<LocalDateTime> {

    @Override
    public void serialize(LocalDateTime utc, JsonGenerator gen, SerializationContext context) {
        gen.writeString(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(ZonaHoraria.aLima(utc)));
    }
}
