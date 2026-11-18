package com.hotelgo.taxiservice.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.TimeZone;

/**
 * Hora del sistema. Todo se GUARDA en UTC (la EC2 y el RDS ya trabajan así, y no depende de dónde corra el
 * servidor) y se MUESTRA en hora de Lima, Perú (UTC-5, sin horario de verano). Las fechas viajan en el JSON con su
 * desfase ("2026-11-17T18:44:42-05:00"): la web y la app Android las interpretan bien en cualquier zona.
 */
public final class ZonaHoraria {

    /** Zona en la que se muestran las fechas. */
    public static final ZoneId LIMA = ZoneId.of("America/Lima");

    private ZonaHoraria() {
    }

    /**
     * Deja la JVM en UTC: {@code LocalDateTime.now()} y el conector de MySQL (serverTimezone=UTC) guardan y leen UTC
     * aunque el servidor tenga otra zona (por ejemplo, una PC de desarrollo en hora de Lima).
     */
    public static void fijarAlmacenamientoEnUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC));
    }

    /** Una fecha guardada en UTC, vista en hora de Lima. */
    public static OffsetDateTime aLima(LocalDateTime utc) {
        return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(LIMA).toOffsetDateTime();
    }

    /** El día de hoy en Lima (no en UTC: después de las 7 pm en Lima ya es "mañana" en UTC). */
    public static LocalDate hoyEnLima() {
        return LocalDate.now(LIMA);
    }
}
