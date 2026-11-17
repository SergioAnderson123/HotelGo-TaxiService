package com.hotelgo.taxiservice.fotos;

import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Habla con la Lambda procesar-foto por HTTPS (Function URL) con la cabecera secreta X-Fotos-Secret. La EC2 no tiene
 * credenciales de AWS: la Lambda es quien firma las subidas y procesa las imagenes.
 */
public class LambdaFotoGateway implements FotoGateway {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final URI url;
    private final String secreto;
    private final HttpClient http;
    private final Duration timeout;

    public LambdaFotoGateway(String url, String secreto) {
        this(url, secreto, Duration.ofSeconds(25));
    }

    LambdaFotoGateway(String url, String secreto, Duration timeout) {
        this.url = URI.create(url);
        this.secreto = secreto == null ? "" : secreto;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public Map<String, Object> presign(String uid, String tipo, String contentType) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("accion", "presign");
        cuerpo.put("uid", uid);
        cuerpo.put("tipo", tipo);
        cuerpo.put("contentType", contentType);
        return llamar(cuerpo);
    }

    @Override
    public Map<String, Object> subir(String uid, String tipo, String dataUrl) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("accion", "subir");
        cuerpo.put("uid", uid);
        cuerpo.put("tipo", tipo);
        cuerpo.put("dataUrl", dataUrl);
        return llamar(cuerpo);
    }

    @Override
    public boolean disponible() {
        return true;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> llamar(Map<String, Object> cuerpo) {
        try {
            HttpRequest req = HttpRequest.newBuilder(url)
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("X-Fotos-Secret", secreto)
                    .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(cuerpo), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, Object> datos = res.body() == null || res.body().isBlank()
                    ? Map.of() : JSON.readValue(res.body(), Map.class);
            if (res.statusCode() == 400 || res.statusCode() == 422) {
                // La Lambda rechazo la peticion o la imagen: es un error del cliente, no del servicio
                throw new IllegalArgumentException(String.valueOf(datos.getOrDefault("detail", "Imagen no válida")));
            }
            if (res.statusCode() / 100 != 2) {
                throw new FotosNoDisponiblesException("El servicio de fotos respondió HTTP " + res.statusCode());
            }
            return datos;
        } catch (IOException e) {
            throw new FotosNoDisponiblesException("No se pudo contactar al servicio de fotos", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FotosNoDisponiblesException("Se interrumpió la llamada al servicio de fotos", e);
        }
    }
}
