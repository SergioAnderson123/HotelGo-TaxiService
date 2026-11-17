package com.hotelgo.taxiservice.fotos;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Con FOTOS_RELAY_URL usa la Lambda procesar-foto; sin ella (desarrollo local) las fotos siguen en base64. */
@Configuration
public class FotosConfig {

    private static final Logger LOG = LoggerFactory.getLogger(FotosConfig.class);

    @Bean
    public FotoGateway fotoGateway(@Value("${hotelgo.fotos.relay-url:}") String url,
                                   @Value("${hotelgo.fotos.relay-secret:}") String secreto) {
        if (url == null || url.isBlank()) {
            LOG.warn("FOTOS_RELAY_URL no esta definida: las fotos no se suben a S3 (siguen en base64).");
            return new FotoGateway() {
                @Override
                public java.util.Map<String, Object> presign(String uid, String tipo, String contentType) {
                    throw new FotosNoDisponiblesException("El almacenamiento de fotos no está configurado");
                }

                @Override
                public java.util.Map<String, Object> subir(String uid, String tipo, String dataUrl) {
                    throw new FotosNoDisponiblesException("El almacenamiento de fotos no está configurado");
                }

                @Override
                public boolean disponible() {
                    return false;
                }
            };
        }
        return new LambdaFotoGateway(url.trim(), secreto);
    }
}
