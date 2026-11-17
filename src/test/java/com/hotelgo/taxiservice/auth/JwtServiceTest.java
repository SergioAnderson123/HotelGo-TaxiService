package com.hotelgo.taxiservice.auth;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtServiceTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void generarYValidarToken_DebeExtraerClaimsDeTaxistaCorrectamente() {
        JwtService jwtService = new JwtService("ClaveSecretaDePruebaHotelGo2026ConHS256", 3600);

        Usuario taxistaUser = new Usuario();
        taxistaUser.setId(2L);
        taxistaUser.setNombres("Carlos");
        taxistaUser.setApellidos("Quispe Mamani");
        taxistaUser.setCorreo("carlos.quispe@gmail.com");
        taxistaUser.setRol(Rol.TAXISTA);
        taxistaUser.setTaxistaId(1L);

        String token = jwtService.generarToken(taxistaUser);
        assertNotNull(token);
        assertEquals(3, token.split("\\.").length);

        Optional<JwtService.JwtClaims> claimsOpt = jwtService.validarToken(token);
        assertTrue(claimsOpt.isPresent());

        JwtService.JwtClaims claims = claimsOpt.get();
        assertEquals("carlos.quispe@gmail.com", claims.correo());
        assertEquals(2L, claims.usuarioId());
        assertEquals(Rol.TAXISTA, claims.rol());
        assertEquals(1L, claims.taxistaId());
        assertNull(claims.hotelId());
        assertEquals("Carlos", claims.nombres());
    }

    @Test
    void generarYValidarToken_DebeExtraerClaimsDeAdminHotelCorrectamente() {
        JwtService jwtService = new JwtService("ClaveSecretaDePruebaHotelGo2026ConHS256", 3600);

        Usuario adminHotel = new Usuario();
        adminHotel.setId(5L);
        adminHotel.setNombres("Roberto");
        adminHotel.setApellidos("Salas");
        adminHotel.setCorreo("reservas@kunturwasi.com");
        adminHotel.setRol(Rol.ADMIN_HOTEL);
        adminHotel.setHotelId(10L);

        String token = jwtService.generarToken(adminHotel);
        Optional<JwtService.JwtClaims> claimsOpt = jwtService.validarToken(token);
        assertTrue(claimsOpt.isPresent());
        assertEquals(Rol.ADMIN_HOTEL, claimsOpt.get().rol());
        assertEquals(10L, claimsOpt.get().hotelId());
        assertNull(claimsOpt.get().taxistaId());
    }

    @Test
    void validarToken_DebeRechazarTokenAlterado() {
        JwtService jwtService = new JwtService("ClaveSecretaDePruebaHotelGo2026ConHS256", 3600);

        Usuario u = new Usuario();
        u.setId(1L);
        u.setNombres("Super");
        u.setCorreo("superadmin@hotelgo.com");
        u.setRol(Rol.SUPERADMIN);

        String token = jwtService.generarToken(u);
        String tokenAlterado = token.substring(0, token.length() - 2) + "XX";

        assertTrue(jwtService.validarToken(tokenAlterado).isEmpty());
    }

    @Test
    void validarToken_DebeRechazarTokenExpirado() {
        JwtService jwtService = new JwtService("ClaveSecretaDePruebaHotelGo2026ConHS256", -10);

        Usuario u = new Usuario();
        u.setId(2L);
        u.setNombres("Carlos");
        u.setCorreo("carlos.quispe@gmail.com");
        u.setRol(Rol.TAXISTA);
        u.setTaxistaId(1L);

        String tokenExpirado = jwtService.generarToken(u);
        assertTrue(jwtService.validarToken(tokenExpirado).isEmpty());
    }

    private static FirebaseTokenService firebaseApagado() {
        return new FirebaseTokenService("", FirebaseTokenService.DEFAULT_JWK_URI);
    }

    @Test
    void jwtAuthenticationFilter_DebeAutenticarConIdTokenDeFirebase() throws Exception {
        JwtService jwtService = new JwtService("ClaveSecretaDePruebaHotelGo2026ConHS256", 3600);
        FirebaseTokenService firebase = mock(FirebaseTokenService.class);
        FirebaseAuthService firebaseAuth = mock(FirebaseAuthService.class);
        FirebaseTokenService.FirebaseIdentity identidad =
                new FirebaseTokenService.FirebaseIdentity("uid-9", "huesped@x.com", true, "Huesped", 1L, 9_999_999_999L);
        when(firebase.verificar("id.token.firebase")).thenReturn(Optional.of(identidad));
        when(firebaseAuth.resolver(identidad)).thenReturn(new JwtService.JwtClaims(
                "huesped@x.com", null, Rol.CLIENTE, null, "Huesped", 1L, 9_999_999_999L, "uid-9"));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, firebase, firebaseAuth);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/viajes");
        request.addHeader("Authorization", "Bearer id.token.firebase");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        Optional<JwtService.JwtClaims> claims = JwtAuthenticationFilter.obtenerClaimsActuales();
        assertTrue(claims.isPresent());
        assertEquals(Rol.CLIENTE, claims.get().rol());
        assertEquals("uid-9", claims.get().firebaseUid());
    }

    @Test
    void jwtAuthenticationFilter_DebeAutenticarConBearerValido() throws Exception {
        JwtService jwtService = new JwtService("ClaveSecretaDePruebaHotelGo2026ConHS256", 3600);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, firebaseApagado(), mock(FirebaseAuthService.class));

        Usuario u = new Usuario();
        u.setId(2L);
        u.setNombres("Carlos");
        u.setCorreo("carlos.quispe@gmail.com");
        u.setRol(Rol.TAXISTA);
        u.setTaxistaId(1L);

        String token = jwtService.generarToken(u);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/taxistas/me");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain, times(1)).doFilter(request, response);
        Optional<Long> taxistaId = JwtAuthenticationFilter.obtenerTaxistaIdAutenticado(null);
        assertTrue(taxistaId.isPresent());
        assertEquals(1L, taxistaId.get());
    }

    @Test
    void jwtAuthenticationFilter_DebeResponder401ConBearerInvalido() throws Exception {
        JwtService jwtService = new JwtService("ClaveSecretaDePruebaHotelGo2026ConHS256", 3600);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, firebaseApagado(), mock(FirebaseAuthService.class));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/taxistas/me");
        request.addHeader("Authorization", "Bearer token.invalido.falso");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("Unauthorized"));
    }
}
