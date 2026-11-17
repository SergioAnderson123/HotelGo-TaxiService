package com.hotelgo.taxiservice.fotos;

import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Pasa a S3 las fotos que estaban guardadas en base64 dentro de MySQL (columnas MEDIUMTEXT). Cada foto se envia a la
 * Lambda, que la valida, la reduce y la publica; despues se guarda la URL en lugar del base64. Si una falla, las
 * demas siguen y esa se queda como estaba (se puede repetir sin riesgo).
 */
@Service
public class FotoMigracionService {

    private static final Logger LOG = LoggerFactory.getLogger(FotoMigracionService.class);

    private final TaxistaRepository taxistaRepository;
    private final FotoGateway gateway;
    private final FotoUrlPolicy policy;

    public FotoMigracionService(TaxistaRepository taxistaRepository, FotoGateway gateway, FotoUrlPolicy policy) {
        this.taxistaRepository = taxistaRepository;
        this.gateway = gateway;
        this.policy = policy;
    }

    public record Resultado(int migradas, int fallidas, int yaMigradas) {
    }

    public Resultado migrar() {
        if (!gateway.disponible()) {
            throw new FotosNoDisponiblesException("El almacenamiento de fotos no está configurado");
        }
        int migradas = 0, fallidas = 0, ya = 0;
        for (Taxista t : taxistaRepository.findAll()) {
            String uid = t.getFirebaseUid() != null && !t.getFirebaseUid().isBlank() ? t.getFirebaseUid() : "t" + t.getId();
            boolean cambio = false;
            for (String tipo : new String[]{"perfil", "vehiculo"}) {
                String actual = "perfil".equals(tipo) ? t.getFotoUrl() : t.getFotoAutoUrl();
                if (actual == null || actual.isBlank()) continue;
                if (!policy.esBase64(actual)) {
                    if (policy.esPropia(actual)) ya++;
                    continue;
                }
                try {
                    Map<String, Object> r = gateway.subir(uid, tipo, actual);
                    String url = String.valueOf(r.get("publicUrl"));
                    if ("perfil".equals(tipo)) t.setFotoUrl(url); else t.setFotoAutoUrl(url);
                    cambio = true;
                    migradas++;
                } catch (RuntimeException e) {
                    fallidas++;
                    LOG.warn("No se pudo migrar la foto {} del taxista {}: {}", tipo, t.getId(), e.getMessage());
                }
            }
            if (cambio) taxistaRepository.save(t);
        }
        return new Resultado(migradas, fallidas, ya);
    }
}
