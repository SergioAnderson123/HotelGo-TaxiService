package com.hotelgo.taxiservice.push;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** El emisor habla con la Lambda por HTTP (aqui un servidor local), con secreto y limpiando tokens invalidos. */
@ExtendWith(MockitoExtension.class)
class RelayPushSenderTest {

    @Mock
    private DispositivoRepository dispositivos;

    private HttpServer servidor;
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    private final AtomicReference<String> secretoRecibido = new AtomicReference<>();
    private volatile int codigoRespuesta = 200;
    private volatile String respuesta = "{\"sent\":1,\"invalidTokens\":[]}";

    @BeforeEach
    void arrancar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", ex -> {
            cuerpoRecibido.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            secretoRecibido.set(ex.getRequestHeaders().getFirst("X-Push-Secret"));
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(codigoRespuesta, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        servidor.start();
    }

    @AfterEach
    void parar() {
        servidor.stop(0);
    }

    private RelayPushSender sender(String secreto) {
        return new RelayPushSender("http://127.0.0.1:" + servidor.getAddress().getPort() + "/", secreto, dispositivos);
    }

    private static PushMensaje mensaje() {
        return new PushMensaje(List.of("tok-1", "tok-2"), "Hola \"mundo\"", "Línea 1\nLínea 2", Map.of("type", "NUEVO_VIAJE"));
    }

    @Test
    void envia_JsonConSecretoYDatos() {
        sender("s3creto").enviar(mensaje());

        assertEquals("s3creto", secretoRecibido.get());
        String json = cuerpoRecibido.get();
        assertTrue(json.contains("\"tokens\":[\"tok-1\",\"tok-2\"]"), json);
        assertTrue(json.contains("\"title\":\"Hola \\\"mundo\\\"\""), json);
        assertTrue(json.contains("\"body\":\"Línea 1\\nLínea 2\""), json);
        assertTrue(json.contains("\"data\":{\"type\":\"NUEVO_VIAJE\"}"), json);
        verifyNoInteractions(dispositivos);
    }

    @Test
    void borraLosTokensQueFcmRechazo() {
        respuesta = "{\"sent\":1,\"invalidTokens\":[\"tok-2\"]}";

        sender("x").enviar(mensaje());

        verify(dispositivos).eliminarTokens(List.of("tok-2"));
    }

    @Test
    void siElRelayFallaNoLanzaExcepcionNiBorraNada() {
        codigoRespuesta = 500;

        assertDoesNotThrow(() -> sender("x").enviar(mensaje()));
        verify(dispositivos, never()).eliminarTokens(any());
    }

    @Test
    void siElRelayNoResponderNoLanzaExcepcion() {
        RelayPushSender caido = new RelayPushSender("http://127.0.0.1:1/", "x", dispositivos);
        assertDoesNotThrow(() -> caido.enviar(mensaje()));
    }

    @Test
    void sinDestinatariosNoLlamaAlRelay() {
        sender("x").enviar(new PushMensaje(List.of(), "t", "c", Map.of()));
        assertNull(cuerpoRecibido.get());
    }

    @Test
    void parseaLaListaDeInvalidos() {
        assertEquals(List.of("a", "b\"c"),
                RelayPushSender.tokensInvalidos("{\"sent\":0,\"invalidTokens\":[\"a\", \"b\\\"c\"]}"));
        assertTrue(RelayPushSender.tokensInvalidos("{\"sent\":3}").isEmpty());
        assertTrue(RelayPushSender.tokensInvalidos(null).isEmpty());
    }
}
