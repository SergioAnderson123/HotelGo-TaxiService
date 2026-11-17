package com.hotelgo.taxiservice.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Elige el emisor de notificaciones: con PUSH_RELAY_URL definida envia a la Lambda; sin ella (desarrollo local)
 * solo registra en el log lo que enviaria. Tambien activa @Async para no demorar la respuesta de la API.
 */
@Configuration
@EnableAsync
public class PushConfig {

    private static final Logger LOG = LoggerFactory.getLogger(PushConfig.class);

    @Bean
    public PushSender pushSender(@Value("${hotelgo.push.relay-url:}") String relayUrl,
                                 @Value("${hotelgo.push.relay-secret:}") String secreto,
                                 DispositivoRepository dispositivos) {
        if (relayUrl == null || relayUrl.isBlank()) {
            LOG.warn("PUSH_RELAY_URL no esta definida: las notificaciones push solo se registran en el log.");
            return mensaje -> LOG.info("[push simulado] {} -> {} destinatarios: {}",
                    mensaje.titulo(), mensaje.tokens() == null ? 0 : mensaje.tokens().size(), mensaje.cuerpo());
        }
        return new RelayPushSender(relayUrl.trim(), secreto, dispositivos);
    }
}
