package com.hotelgo.taxiservice.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Envía las notificaciones a la Lambda "notificar-fcm" (URL HTTPS) con una cabecera secreta. La Lambda es la única
 * que tiene la credencial de Firebase: la EC2 no guarda ninguna clave de FCM.
 * La Lambda responde {"invalidTokens":[...]} con los tokens que FCM rechazó, y aquí se borran de la base.
 */
public class RelayPushSender implements PushSender {

    private static final Logger LOG = LoggerFactory.getLogger(RelayPushSender.class);
    private static final Pattern INVALIDOS = Pattern.compile("\"invalidTokens\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL);
    private static final Pattern STRING = Pattern.compile("\"((?:\\\\.|[^\"\\\\])*)\"");

    private final HttpClient http;
    private final URI url;
    private final String secreto;
    private final DispositivoRepository dispositivos;

    public RelayPushSender(String relayUrl, String secreto, DispositivoRepository dispositivos) {
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.url = URI.create(relayUrl);
        this.secreto = secreto;
        this.dispositivos = dispositivos;
    }

    @Override
    public void enviar(PushMensaje m) {
        if (m == null || m.tokens() == null || m.tokens().isEmpty()) {
            return;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(url)
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("X-Push-Secret", secreto == null ? "" : secreto)
                    .POST(HttpRequest.BodyPublishers.ofString(aJson(m)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                LOG.warn("El relay de push respondio {} ({} destinatarios)", response.statusCode(), m.tokens().size());
                return;
            }
            List<String> invalidos = tokensInvalidos(response.body());
            if (!invalidos.isEmpty()) {
                int borrados = dispositivos.eliminarTokens(invalidos);
                LOG.info("Se eliminaron {} tokens FCM invalidos", borrados);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOG.warn("No se pudo enviar la notificacion push: {}", e.toString());
        }
    }

    static String aJson(PushMensaje m) {
        StringBuilder sb = new StringBuilder("{\"tokens\":[");
        for (int i = 0; i < m.tokens().size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(texto(m.tokens().get(i)));
        }
        sb.append("],\"title\":").append(texto(m.titulo()))
                .append(",\"body\":").append(texto(m.cuerpo()))
                .append(",\"data\":{");
        boolean primero = true;
        if (m.datos() != null) {
            for (Map.Entry<String, String> e : m.datos().entrySet()) {
                if (!primero) sb.append(',');
                sb.append(texto(e.getKey())).append(':').append(texto(e.getValue()));
                primero = false;
            }
        }
        return sb.append("}}").toString();
    }

    static List<String> tokensInvalidos(String json) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        Matcher lista = INVALIDOS.matcher(json);
        if (!lista.find()) return out;
        Matcher s = STRING.matcher(lista.group(1));
        while (s.find()) {
            out.add(s.group(1).replace("\\\"", "\"").replace("\\\\", "\\"));
        }
        return out;
    }

    private static String texto(String valor) {
        if (valor == null) return "\"\"";
        StringBuilder sb = new StringBuilder("\"");
        for (char c : valor.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
