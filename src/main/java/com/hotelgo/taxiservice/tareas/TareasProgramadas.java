package com.hotelgo.taxiservice.tareas;

import com.hotelgo.taxiservice.push.DispositivoRepository;
import com.hotelgo.taxiservice.viaje.ViajeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDateTime;

/**
 * Tareas periodicas de mantenimiento. Se desactivan con {@code hotelgo.tareas.habilitadas=false}.
 * - Expirar los servicios SOLICITADOS que nadie acepto (el huesped recibe un aviso y puede volver a pedir).
 * - Borrar los tokens de notificaciones que no se renuevan hace meses (celulares que ya no se usan).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "hotelgo.tareas.habilitadas", havingValue = "true", matchIfMissing = true)
public class TareasProgramadas {

    private static final Logger LOG = LoggerFactory.getLogger(TareasProgramadas.class);

    private final ViajeService viajeService;
    private final DispositivoRepository dispositivoRepository;
    private final long minutosParaExpirar;
    private final long diasParaOlvidarDispositivo;

    public TareasProgramadas(ViajeService viajeService, DispositivoRepository dispositivoRepository,
                             @Value("${hotelgo.tareas.viaje-expira-minutos:30}") long minutosParaExpirar,
                             @Value("${hotelgo.tareas.dispositivo-expira-dias:60}") long diasParaOlvidarDispositivo) {
        this.viajeService = viajeService;
        this.dispositivoRepository = dispositivoRepository;
        this.minutosParaExpirar = minutosParaExpirar;
        this.diasParaOlvidarDispositivo = diasParaOlvidarDispositivo;
    }

    @Scheduled(fixedDelayString = "${hotelgo.tareas.viaje-revision-ms:60000}", initialDelayString = "${hotelgo.tareas.viaje-revision-ms:60000}")
    public void expirarViajesSinTaxista() {
        try {
            int n = viajeService.expirarSolicitados(LocalDateTime.now().minusMinutes(minutosParaExpirar));
            if (n > 0) LOG.info("{} servicio(s) de taxi expirado(s) sin que ningun taxista los aceptara", n);
        } catch (Exception e) {
            LOG.warn("No se pudo revisar los servicios sin taxista", e);
        }
    }

    @Scheduled(cron = "${hotelgo.tareas.limpieza-dispositivos-cron:0 30 4 * * *}")
    public void limpiarDispositivosViejos() {
        try {
            int n = dispositivoRepository.eliminarAnterioresA(LocalDateTime.now().minusDays(diasParaOlvidarDispositivo));
            if (n > 0) LOG.info("{} token(s) de notificaciones sin uso eliminados", n);
        } catch (Exception e) {
            LOG.warn("No se pudo limpiar los dispositivos viejos", e);
        }
    }
}
