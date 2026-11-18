package com.hotelgo.taxiservice.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Mientras un usuario de la web tenga una contraseña temporal (la creó el Superadmin), solo puede ir a la pantalla
 * de cambio de contraseña o cerrar sesión. No se registra como @Component: se agrega a la cadena de seguridad.
 */
public class CambioPasswordObligatorioFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null && Boolean.TRUE.equals(session.getAttribute(AuthController.SESSION_DEBE_CAMBIAR_PASSWORD))
                && !permitida(request.getRequestURI())) {
            if (request.getRequestURI().startsWith("/api/")) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\","
                        + "\"message\":\"Debes cambiar tu contraseña temporal antes de continuar.\","
                        + "\"debeCambiarPassword\":true}");
            } else {
                response.sendRedirect("/cambiar-password");
            }
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean permitida(String uri) {
        return uri.equals("/cambiar-password") || uri.equals("/api/auth/cambiar-password")
                || uri.equals("/logout") || uri.equals("/api/auth/logout") || uri.equals("/api/auth/me")
                || uri.equals("/login-admin") || uri.equals("/processLogin") || uri.equals("/error")
                || uri.startsWith("/css/") || uri.startsWith("/js/") || uri.startsWith("/img/")
                || uri.startsWith("/rb/") || uri.startsWith("/images/") || uri.equals("/index.css")
                || uri.equals("/favicon.ico") || uri.equals("/landing") || uri.equals("/");
    }
}
