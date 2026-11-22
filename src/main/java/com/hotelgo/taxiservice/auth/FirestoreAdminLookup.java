package com.hotelgo.taxiservice.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reconoce a un administrador de hotel que solo existe en Firestore (la app móvil), sin clave de servicio:
 * reenvía a la API REST de Firestore el MISMO ID token de Firebase con el que la app llamó a esta API, de modo
 * que las reglas de seguridad de Firestore deciden qué puede leer ese usuario.
 *
 * <ol>
 *   <li>{@code cuentas/{uid}}: su dueño la puede leer; trae el rol ({@code admin}) y el {@code usuarioId}.
 *       El rol no se puede editar y solo se puede crear como admin con un correo que coincida con el del
 *       administrador que dio de alta el superadmin.</li>
 *   <li>{@code usuarios/{usuarioId}}: el administrador creado por el superadmin. Debe estar activo, su correo
 *       debe ser el de esta cuenta y de ahí sale el hotel asignado ({@code hotelAsignadoId}).</li>
 * </ol>
 *
 * Cualquier fallo o duda (sin red, documento ausente, reglas que niegan la lectura) devuelve vacío, o sea que la
 * persona se trata como huésped: nunca se concede acceso de más. El resultado se guarda 60 segundos por uid.
 */
@Service
public class FirestoreAdminLookup {

    private static final Logger LOG = LoggerFactory.getLogger(FirestoreAdminLookup.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final long TTL_MS = 60_000;
    private static final int MAX_CACHE = 500;
    static final String ROL_ADMIN = "admin";

    /** Hotel que administra ({@code null} si el superadmin aún no le asignó ninguno). */
    public record AdminDeHotel(Long hotelId) {}

    private record Entrada(AdminDeHotel valor, long expira) {}

    private final String base;
    private final HttpClient http;
    private final Map<String, Entrada> cache = new ConcurrentHashMap<>();

    @Autowired
    public FirestoreAdminLookup(
            @Value("${hotelgo.firebase.project-id:}") String projectId,
            @Value("${hotelgo.firebase.firestore-base-url:https://firestore.googleapis.com}") String baseUrl) {
        this.base = projectId == null || projectId.isBlank() ? null
                : baseUrl + "/v1/projects/" + projectId.trim() + "/databases/(default)/documents";
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    public boolean habilitado() {
        return base != null;
    }

    public Optional<AdminDeHotel> buscar(String uid, String correo, String idToken) {
        if (base == null || uid == null || uid.isBlank() || idToken == null || idToken.isBlank()) {
            return Optional.empty();
        }
        long ahora = System.currentTimeMillis();
        Entrada guardada = cache.get(uid);
        if (guardada != null && guardada.expira() > ahora) {
            return Optional.ofNullable(guardada.valor());
        }
        try {
            AdminDeHotel valor = consultar(uid, correo, idToken);
            if (cache.size() > MAX_CACHE) {
                cache.clear();
            }
            cache.put(uid, new Entrada(valor, ahora + TTL_MS));
            return Optional.ofNullable(valor);
        } catch (IOException | RuntimeException e) {
            // Un fallo de red no se guarda: la próxima petición vuelve a intentarlo
            LOG.warn("No se pudo consultar Firestore para reconocer al administrador {}: {}", uid, e.getMessage());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    private AdminDeHotel consultar(String uid, String correo, String idToken) throws IOException, InterruptedException {
        Map<String, Object> cuenta = leer("/cuentas/" + codificar(uid), idToken);
        if (cuenta == null || !ROL_ADMIN.equals(texto(cuenta, "rol"))
                || Boolean.FALSE.equals(booleano(cuenta, "activo"))) {
            return null;
        }
        Long usuarioId = entero(cuenta, "usuarioId");
        if (usuarioId == null) {
            return null;
        }
        Map<String, Object> usuario = leer("/usuarios/" + usuarioId, idToken);
        if (usuario == null || !Boolean.TRUE.equals(booleano(usuario, "activo"))) {
            return null;
        }
        String correoUsuario = texto(usuario, "correo");
        if (correo == null || correoUsuario == null || !correoUsuario.equalsIgnoreCase(correo)) {
            return null;
        }
        Long hotelId = entero(usuario, "hotelAsignadoId");
        return new AdminDeHotel(hotelId != null && hotelId > 0 ? hotelId : null);
    }

    /** Campos del documento ({@code fields}) o {@code null} si no existe o las reglas no dejan leerlo. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> leer(String ruta, String idToken) throws IOException, InterruptedException {
        HttpRequest peticion = HttpRequest.newBuilder(URI.create(base + ruta))
                .timeout(Duration.ofSeconds(4))
                .header("Authorization", "Bearer " + idToken)
                .GET()
                .build();
        HttpResponse<String> respuesta = http.send(peticion, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        int codigo = respuesta.statusCode();
        if (codigo == 404 || codigo == 403) {
            return null;
        }
        if (codigo / 100 != 2) {
            throw new IOException("Firestore respondió HTTP " + codigo);
        }
        Map<String, Object> documento = JSON.readValue(respuesta.body(), Map.class);
        Object campos = documento.get("fields");
        return campos instanceof Map ? (Map<String, Object>) campos : Map.of();
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    private static Object valorDe(Map<String, Object> campos, String nombre, String tipo) {
        return campos.get(nombre) instanceof Map<?, ?> campo ? campo.get(tipo) : null;
    }

    private static String texto(Map<String, Object> campos, String nombre) {
        return valorDe(campos, nombre, "stringValue") instanceof String s ? s : null;
    }

    private static Boolean booleano(Map<String, Object> campos, String nombre) {
        return valorDe(campos, nombre, "booleanValue") instanceof Boolean b ? b : null;
    }

    /** Firestore entrega los enteros como texto ({@code integerValue: "5"}). */
    private static Long entero(Map<String, Object> campos, String nombre) {
        Object entero = valorDe(campos, nombre, "integerValue");
        try {
            if (entero instanceof String s) {
                return Long.parseLong(s);
            }
            if (entero instanceof Number n) {
                return n.longValue();
            }
            Object decimal = valorDe(campos, nombre, "doubleValue");
            return decimal instanceof Number n ? Long.valueOf(n.longValue()) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
