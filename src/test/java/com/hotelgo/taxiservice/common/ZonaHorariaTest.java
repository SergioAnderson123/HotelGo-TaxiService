package com.hotelgo.taxiservice.common;

import com.hotelgo.taxiservice.viaje.dto.ViajeResponse;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Las fechas se guardan en UTC y se entregan en hora de Lima (UTC-5, sin horario de verano). */
class ZonaHorariaTest {

    @Test
    void aLima_restaCincoHoras() {
        OffsetDateTime lima = ZonaHoraria.aLima(LocalDateTime.of(2026, 11, 17, 23, 44, 42));
        assertEquals(OffsetDateTime.of(2026, 11, 17, 18, 44, 42, 0, ZoneOffset.ofHours(-5)), lima);
    }

    @Test
    void aLima_cruzaLaMedianocheHaciaElDiaAnterior() {
        // 3 a. m. UTC del 18 es 10 p. m. del 17 en Lima: el día cambia
        OffsetDateTime lima = ZonaHoraria.aLima(LocalDateTime.of(2026, 11, 18, 3, 0));
        assertEquals(17, lima.getDayOfMonth());
        assertEquals(22, lima.getHour());
    }

    @Test
    void aLima_enVeranoDelNorteTambienEsMenosCinco() {
        // Perú no usa horario de verano
        assertEquals(ZoneOffset.ofHours(-5), ZonaHoraria.aLima(LocalDateTime.of(2026, 7, 1, 12, 0)).getOffset());
    }

    @Test
    void hoyEnLima_esElDiaDelCalendarioDeLima() {
        assertEquals(ZonedDateTime.now(ZonaHoraria.LIMA).toLocalDate(), ZonaHoraria.hoyEnLima());
    }

    @Test
    void fijarAlmacenamientoEnUtc_dejaLaJvmEnUtc() {
        TimeZone antes = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Lima"));
            ZonaHoraria.fijarAlmacenamientoEnUtc();
            assertEquals("UTC", TimeZone.getDefault().getID());
        } finally {
            TimeZone.setDefault(antes);
        }
    }

    @Test
    void elJsonDeUnViajeLlevaLasFechasEnHoraDeLimaConSuDesfase() throws Exception {
        ViajeResponse viaje = new ViajeResponse();
        viaje.setCodigoReserva("HG-NDSL9K");
        viaje.setFechaSolicitud(LocalDateTime.of(2026, 11, 17, 23, 44, 42));
        viaje.setFechaAsignacion(LocalDateTime.of(2026, 11, 17, 23, 44, 49));
        viaje.setUbicacion(new ViajeResponse.Ubicacion(-13.5, -71.9, LocalDateTime.of(2026, 11, 17, 23, 45, 0)));

        String json = JsonMapper.builder().build().writeValueAsString(viaje);

        assertTrue(json.contains("\"fechaSolicitud\":\"2026-11-17T18:44:42-05:00\""), json);
        assertTrue(json.contains("\"fechaAsignacion\":\"2026-11-17T18:44:49-05:00\""), json);
        assertTrue(json.contains("\"actualizada\":\"2026-11-17T18:45:00-05:00\""), json);
    }
}
