package com.hotelgo.taxiservice.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Limite de peticiones por IP y por minuto (ventana fija, en memoria):
 * - "auth": inicios de sesion y autoregistro (frena adivinar contrasenas y el spam de registros);
 * - "api": el resto de /api/** (la app consulta cada 5 s, o sea ~12 por minuto por celular).
 * Al excederlo responde 429 con Retry-After. Una sola instancia de EC2: no hace falta un almacen compartido.
 * Detras del API Gateway la IP real es el ultimo for= de la cabecera Forwarded (la que agrego el gateway; los
 * anteriores los puede escribir el cliente). Sin esa cabecera se usa X-Forwarded-For y, por ultimo, la IP de la conexion.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long VENTANA_MS = 60_000L;
    private static final int MAX_CLAVES = 20_000;

    private record Ventana(long inicio, int cuenta) {
    }

    private final boolean habilitado;
    private final int limiteAuth;
    private final int limiteApi;
    private final boolean confiarEnReenvio;
    private final LongSupplier reloj;
    private final Map<String, Ventana> ventanas = new ConcurrentHashMap<>();

    @Autowired
    public RateLimitFilter(@Value("${hotelgo.ratelimit.enabled:true}") boolean habilitado,
                           @Value("${hotelgo.ratelimit.auth-por-minuto:10}") int limiteAuth,
                           @Value("${hotelgo.ratelimit.api-por-minuto:300}") int limiteApi,
                           @Value("${hotelgo.ratelimit.confiar-x-forwarded-for:true}") boolean confiarEnReenvio) {
        this(habilitado, limiteAuth, limiteApi, confiarEnReenvio, System::currentTimeMillis);
    }

    RateLimitFilter(boolean habilitado, int limiteAuth, int limiteApi, boolean confiarEnReenvio, LongSupplier reloj) {
        this.habilitado = habilitado;
        this.limiteAuth = limiteAuth;
        this.limiteApi = limiteApi;
        this.confiarEnReenvio = confiarEnReenvio;
        this.reloj = reloj;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String cubeta = cubeta(request);
        if (!habilitado || cubeta == null) {
            chain.doFilter(request, response);
            return;
        }
        int limite = "auth".equals(cubeta) ? limiteAuth : limiteApi;
        long ahora = reloj.getAsLong();
        String clave = cubeta + "|" + ipCliente(request);

        if (ventanas.size() > MAX_CLAVES) {
            ventanas.entrySet().removeIf(e -> ahora - e.getValue().inicio() >= VENTANA_MS);
        }
        Ventana v = ventanas.compute(clave, (k, actual) ->
                actual == null || ahora - actual.inicio() >= VENTANA_MS
                        ? new Ventana(ahora, 1)
                        : new Ventana(actual.inicio(), actual.cuenta() + 1));

        if (v.cuenta() > limite) {
            long segundos = Math.max(1, (VENTANA_MS - (ahora - v.inicio()) + 999) / 1000);
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(segundos));
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\","
                    + "\"message\":\"Demasiadas solicitudes. Intenta de nuevo en " + segundos + " segundos\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    /** null = esta ruta no se limita (paginas y recursos estaticos del panel web). */
    static String cubeta(HttpServletRequest request) {
        String ruta = request.getRequestURI();
        if (ruta == null) return null;
        String metodo = request.getMethod();
        if (ruta.equals("/processLogin") || ruta.equals("/api/auth/login") || ruta.equals("/api/auth/login-admin")
                || ruta.equals("/api/auth/firebase")
                || ("POST".equalsIgnoreCase(metodo) && ruta.equals("/api/taxistas"))) {
            return "auth";
        }
        return ruta.startsWith("/api/") ? "api" : null;
    }

    /** Ultimo for=... de la cabecera Forwarded (RFC 7239), p. ej. "by=1.2.3.4;for=9.9.9.9,for=203.0.113.5;proto=https". */
    private static final java.util.regex.Pattern FOR = java.util.regex.Pattern.compile("for=\"?\\[?([^;,\"\\]]+)");

    String ipCliente(HttpServletRequest request) {
        if (confiarEnReenvio) {
            // El API Gateway (HTTP API) no envia X-Forwarded-For: manda Forwarded con la IP real del cliente al final
            // (descarta lo que el cliente escriba en esas cabeceras y agrega la suya)
            String fwd = request.getHeader("Forwarded");
            if (fwd != null && !fwd.isBlank()) {
                java.util.regex.Matcher m = FOR.matcher(fwd);
                String ultimo = null;
                while (m.find()) ultimo = m.group(1).trim();
                if (ultimo != null && !ultimo.isEmpty()) return ultimo.replaceAll("^(\\d+\\.\\d+\\.\\d+\\.\\d+):\\d+$", "$1");
            }
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                String[] partes = xff.split(",");
                return partes[partes.length - 1].trim();
            }
        }
        return request.getRemoteAddr();
    }
}
