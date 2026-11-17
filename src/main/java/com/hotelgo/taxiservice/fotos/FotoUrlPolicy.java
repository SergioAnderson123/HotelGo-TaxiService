package com.hotelgo.taxiservice.fotos;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * Que valores se aceptan en fotoUrl / fotoAutoUrl:
 * - una URL de nuestro bucket (pub/<uid>/<id>.jpg), que es lo normal desde la Fase 4;
 * - (transicion) una imagen en base64 "data:image/...", mientras {@code hotelgo.fotos.permitir-base64} sea true;
 * - (transicion) una URL https externa, mientras {@code hotelgo.fotos.permitir-externas} sea true.
 * Todo lo demas (javascript:, http:, rutas relativas, base64 gigantes) se rechaza con 400.
 */
@Component
public class FotoUrlPolicy {

    private static final int MAX_BASE64_CARACTERES = 3_000_000;
    private static final Pattern RUTA_PROPIA = Pattern.compile("^pub/[A-Za-z0-9_-]{1,128}/[0-9a-f]{32}\\.jpg$");
    private static final Pattern MINIATURA = Pattern.compile("^(.*/pub/[A-Za-z0-9_-]{1,128}/[0-9a-f]{32})\\.jpg$");

    private final String baseUrl;
    private final boolean permitirBase64;
    private final boolean permitirExternas;

    public FotoUrlPolicy(@Value("${hotelgo.fotos.base-url:}") String baseUrl,
                         @Value("${hotelgo.fotos.permitir-base64:true}") boolean permitirBase64,
                         @Value("${hotelgo.fotos.permitir-externas:true}") boolean permitirExternas) {
        String b = baseUrl == null ? "" : baseUrl.trim();
        this.baseUrl = b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
        this.permitirBase64 = permitirBase64;
        this.permitirExternas = permitirExternas;
    }

    /** Devuelve el valor tal cual si es aceptable; lanza IllegalArgumentException (400) si no. */
    public String validar(String valor, String campo) {
        if (valor == null || valor.isBlank()) return valor;
        String v = valor.trim();
        if (esPropia(v)) return v;
        if (v.startsWith("data:image/")) {
            if (!permitirBase64) {
                throw new IllegalArgumentException(campo + ": sube la foto con /api/fotos/presign (ya no se acepta base64)");
            }
            if (v.length() > MAX_BASE64_CARACTERES) {
                throw new IllegalArgumentException(campo + ": la imagen es demasiado grande");
            }
            return v;
        }
        if (v.startsWith("https://") && permitirExternas && v.length() <= 2000) return v;
        throw new IllegalArgumentException(campo + ": no es una foto válida (usa /api/fotos/presign)");
    }

    public boolean esPropia(String url) {
        if (url == null || baseUrl.isEmpty()) return false;
        String prefijo = baseUrl + "/";
        return url.startsWith(prefijo) && RUTA_PROPIA.matcher(url.substring(prefijo.length())).matches();
    }

    public boolean esBase64(String url) {
        return url != null && url.startsWith("data:image/");
    }

    /** URL de la miniatura (320 px) de una foto propia; para cualquier otro valor, el mismo valor. */
    public String miniatura(String url) {
        if (url == null) return null;
        var m = MINIATURA.matcher(url);
        return esPropia(url) && m.matches() ? m.group(1) + "_thumb.jpg" : url;
    }
}
