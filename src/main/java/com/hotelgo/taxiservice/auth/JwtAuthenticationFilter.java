package com.hotelgo.taxiservice.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Filtro de seguridad que intercepta el header {@code Authorization: Bearer <token>}
 * enviado por la aplicación móvil Android y autentica al taxista o superadmin en el
 * contexto de Spring Security.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ATTR_JWT_CLAIMS = "jwtClaims";

    private final JwtService jwtService;
    private final FirebaseTokenService firebaseTokenService;
    private final FirebaseAuthService firebaseAuthService;

    public JwtAuthenticationFilter(JwtService jwtService,
                                   FirebaseTokenService firebaseTokenService,
                                   FirebaseAuthService firebaseAuthService) {
        this.jwtService = jwtService;
        this.firebaseTokenService = firebaseTokenService;
        this.firebaseAuthService = firebaseAuthService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = authHeader.substring(7).trim();
            // 1) Token propio (panel web / login por correo)  2) ID token de Firebase (app móvil)
            Optional<JwtService.JwtClaims> claimsOpt = jwtService.validarToken(token);
            if (claimsOpt.isEmpty()) {
                claimsOpt = firebaseTokenService.verificar(token).map(id -> firebaseAuthService.resolver(id, token));
            }

            if (claimsOpt.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write(
                        "{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Token Bearer inválido o expirado\"}"
                );
                return;
            }

            JwtService.JwtClaims claims = claimsOpt.get();

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    claims,
                    null,
                    List.of(
                            new SimpleGrantedAuthority(claims.rol().name()),
                            new SimpleGrantedAuthority("ROLE_" + claims.rol().name())
                    )
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);

            request.setAttribute(ATTR_JWT_CLAIMS, claims);
            if (claims.usuarioId() != null) {
                request.setAttribute(AuthController.SESSION_USUARIO, claims.usuarioId());
            }
            if (claims.taxistaId() != null) {
                request.setAttribute(AuthController.SESSION_TAXISTA, claims.taxistaId());
            }
            if (claims.hotelId() != null) {
                request.setAttribute(AuthController.SESSION_HOTEL, claims.hotelId());
            }
            if (claims.rol() == Rol.SUPERADMIN) {
                request.setAttribute(AuthController.SESSION_ADMIN, claims.usuarioId());
            }
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Extrae los claims JWT del contexto de seguridad actual, si la petición fue autenticada con Bearer token.
     */
    public static Optional<JwtService.JwtClaims> obtenerClaimsActuales() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof JwtService.JwtClaims claims) {
            return Optional.of(claims);
        }
        return Optional.empty();
    }

    /**
     * Obtiene el {@code taxistaId} autenticado ya sea mediante JWT Bearer token (app móvil)
     * o mediante {@link HttpSession} (portal web).
     */
    public static Optional<Long> obtenerTaxistaIdAutenticado(HttpSession session) {
        Optional<JwtService.JwtClaims> claims = obtenerClaimsActuales();
        if (claims.isPresent() && claims.get().taxistaId() != null) {
            return Optional.of(claims.get().taxistaId());
        }
        if (session != null) {
            Object sessionTaxista = session.getAttribute(AuthController.SESSION_TAXISTA);
            if (sessionTaxista instanceof Long id) {
                return Optional.of(id);
            }
            if (session.getAttribute("usuario") instanceof Usuario u && u.getTaxistaId() != null) {
                return Optional.of(u.getTaxistaId());
            }
        }
        return Optional.empty();
    }

    /**
     * Obtiene el {@code hotelId} autenticado cuando quien llama tiene rol {@link Rol#ADMIN_HOTEL}
     * (mediante JWT Bearer token o {@link HttpSession}).
     */
    public static Optional<Long> obtenerHotelIdAutenticado(HttpSession session) {
        Optional<JwtService.JwtClaims> claims = obtenerClaimsActuales();
        if (claims.isPresent()) {
            return claims.filter(c -> c.rol() == Rol.ADMIN_HOTEL && c.hotelId() != null)
                    .map(JwtService.JwtClaims::hotelId);
        }
        if (session != null && session.getAttribute(AuthController.SESSION_ADMIN) == null) {
            Object sessionHotel = session.getAttribute(AuthController.SESSION_HOTEL);
            if (sessionHotel instanceof Long id) {
                return Optional.of(id);
            }
            if (session.getAttribute("usuario") instanceof Usuario u
                    && u.getRol() == Rol.ADMIN_HOTEL && u.getHotelId() != null) {
                return Optional.of(u.getHotelId());
            }
        }
        return Optional.empty();
    }
}
