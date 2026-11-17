package com.hotelgo.taxiservice.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Solo atiende peticiones que pasaron por el API Gateway. El gateway agrega la cabecera secreta
 * {@code X-Origin-Verify}; quien llame directo a la IP de la EC2 (saltandose HTTPS, los limites del gateway y sus
 * registros) recibe 403. Sin {@code hotelgo.origin-verify} (ORIGIN_VERIFY_SECRET) el filtro no hace nada: desarrollo local.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class OriginVerifyFilter extends OncePerRequestFilter {

    public static final String CABECERA = "X-Origin-Verify";

    private final byte[] esperado;

    public OriginVerifyFilter(@Value("${hotelgo.origin-verify:}") String secreto) {
        this.esperado = secreto == null || secreto.isBlank() ? null : secreto.trim().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (esperado == null) {
            chain.doFilter(request, response);
            return;
        }
        String recibido = request.getHeader(CABECERA);
        // Comparacion en tiempo constante: no revela cuantos caracteres coinciden
        boolean valido = recibido != null
                && MessageDigest.isEqual(recibido.trim().getBytes(StandardCharsets.UTF_8), esperado);
        if (!valido) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Acceso directo no permitido\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
