package com.hotelgo.taxiservice.fotos;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** La pasarela habla con la Lambda con el secreto, entiende sus respuestas y traduce sus errores. */
class LambdaFotoGatewayTest {

    private HttpServer server;
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    private final AtomicReference<String> secretoRecibido = new AtomicReference<>();
    private volatile int codigo = 200;
    private volatile String respuesta = "{}";

    @BeforeEach
    void arrancar() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            cuerpoRecibido.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            secretoRecibido.set(ex.getRequestHeaders().getFirst("X-Fotos-Secret"));
            byte[] b = respuesta.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(codigo, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void detener() {
        server.stop(0);
    }

    private LambdaFotoGateway gateway() {
        return new LambdaFotoGateway("http://127.0.0.1:" + server.getAddress().getPort() + "/", "s3creto", Duration.ofSeconds(5));
    }

    @Test
    void presignEnviaElSecretoYDevuelveLaSubidaFirmada() {
        respuesta = "{\"url\":\"https://b.s3.amazonaws.com/\",\"fields\":{\"key\":\"raw/u/x.jpg\",\"policy\":\"p\"},"
                + "\"key\":\"raw/u/x.jpg\",\"publicUrl\":\"https://b.s3.amazonaws.com/pub/u/x.jpg\",\"maxBytes\":5242880}";

        Map<String, Object> r = gateway().presign("uid-1", "perfil", "image/jpeg");

        assertEquals("s3creto", secretoRecibido.get());
        assertTrue(cuerpoRecibido.get().contains("\"accion\":\"presign\""));
        assertTrue(cuerpoRecibido.get().contains("\"uid\":\"uid-1\""));
        assertTrue(cuerpoRecibido.get().contains("\"contentType\":\"image/jpeg\""));
        assertEquals("https://b.s3.amazonaws.com/pub/u/x.jpg", r.get("publicUrl"));
        assertInstanceOf(Map.class, r.get("fields"));
        assertEquals("p", ((Map<?, ?>) r.get("fields")).get("policy"));
    }

    @Test
    void subirEnviaLaImagenEnBase64() {
        respuesta = "{\"publicUrl\":\"https://b/pub/u/x.jpg\",\"thumbUrl\":\"https://b/pub/u/x_thumb.jpg\"}";

        Map<String, Object> r = gateway().subir("uid-1", "vehiculo", "data:image/jpeg;base64,AAAA");

        assertTrue(cuerpoRecibido.get().contains("\"accion\":\"subir\""));
        assertTrue(cuerpoRecibido.get().contains("data:image/jpeg;base64,AAAA"));
        assertEquals("https://b/pub/u/x.jpg", r.get("publicUrl"));
    }

    @Test
    void unRechazoDeLaLambdaPorImagenInvalidaEsUnErrorDelCliente() {
        codigo = 422;
        respuesta = "{\"error\":\"imagen_invalida\",\"detail\":\"no es una imagen valida (UnidentifiedImageError)\"}";

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> gateway().subir("u", "perfil", "data:image/jpeg;base64,AAAA"));
        assertTrue(e.getMessage().contains("no es una imagen valida"));
    }

    @Test
    void unErrorDelServicioEsUn503() {
        codigo = 502;
        respuesta = "{\"error\":\"s3_unavailable\"}";
        assertThrows(FotosNoDisponiblesException.class, () -> gateway().presign("u", "perfil", "image/jpeg"));
        codigo = 401;
        assertThrows(FotosNoDisponiblesException.class, () -> gateway().presign("u", "perfil", "image/jpeg"));
    }

    @Test
    void sinConexionEsUn503() {
        server.stop(0);
        assertThrows(FotosNoDisponiblesException.class, () -> gateway().presign("u", "perfil", "image/jpeg"));
    }
}
