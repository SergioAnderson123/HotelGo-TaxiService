package com.hotelgo.taxiservice.common;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/** Limite por IP y por minuto, con reloj simulado. */
class RateLimitFilterTest {

    private final AtomicLong ahora = new AtomicLong(1_000_000L);

    private RateLimitFilter filtro(int auth, int api) {
        return new RateLimitFilter(true, auth, api, true, ahora::get);
    }

    private MockHttpServletResponse llamar(RateLimitFilter f, String metodo, String ruta, String xff) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(metodo, ruta);
        req.setRemoteAddr("10.0.0.9"); // IP del gateway: no es la del cliente
        if (xff != null) req.addHeader("X-Forwarded-For", xff);
        MockHttpServletResponse res = new MockHttpServletResponse();
        f.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void elIntentoNumeroOnceDeLoginEnUnMinutoSeRechaza() throws Exception {
        RateLimitFilter f = filtro(10, 300);
        for (int i = 1; i <= 10; i++) {
            assertEquals(200, llamar(f, "POST", "/api/auth/login", "203.0.113.5").getStatus(), "intento " + i);
        }
        MockHttpServletResponse res = llamar(f, "POST", "/api/auth/login", "203.0.113.5");
        assertEquals(429, res.getStatus());
        assertNotNull(res.getHeader("Retry-After"));
        assertTrue(res.getContentAsString().contains("Demasiadas solicitudes"));
    }

    @Test
    void cadaIpTieneSuPropioContador() throws Exception {
        RateLimitFilter f = filtro(2, 300);
        llamar(f, "POST", "/api/auth/login", "203.0.113.5");
        llamar(f, "POST", "/api/auth/login", "203.0.113.5");
        assertEquals(429, llamar(f, "POST", "/api/auth/login", "203.0.113.5").getStatus());
        assertEquals(200, llamar(f, "POST", "/api/auth/login", "198.51.100.7").getStatus());
    }

    @Test
    void despuesDeUnMinutoSeReinicia() throws Exception {
        RateLimitFilter f = filtro(1, 300);
        assertEquals(200, llamar(f, "POST", "/api/auth/login", "203.0.113.5").getStatus());
        assertEquals(429, llamar(f, "POST", "/api/auth/login", "203.0.113.5").getStatus());
        ahora.addAndGet(60_001);
        assertEquals(200, llamar(f, "POST", "/api/auth/login", "203.0.113.5").getStatus());
    }

    @Test
    void usaLaUltimaIpDeXForwardedForPorqueLasAnterioresLasEscribeElCliente() throws Exception {
        RateLimitFilter f = filtro(1, 300);
        // el atacante cambia el primer valor en cada intento, pero el gateway siempre agrega su IP real al final
        assertEquals(200, llamar(f, "POST", "/api/auth/login", "1.1.1.1, 203.0.113.5").getStatus());
        assertEquals(429, llamar(f, "POST", "/api/auth/login", "2.2.2.2, 203.0.113.5").getStatus());
    }

    @Test
    void conElApiGatewayLaIpRealEsElUltimoForDeLaCabeceraForwarded() throws Exception {
        RateLimitFilter f = filtro(1, 300);
        // formato real del gateway: el gateway agrega la IP del cliente al final; el nodo (by=) cambia en cada llamada
        assertEquals(200, llamarConForwarded(f, "by=3.235.32.182;for=7.7.7.7,for=203.0.113.5;host=x;proto=https").getStatus());
        assertEquals(429, llamarConForwarded(f, "by=3.235.39.120;for=8.8.8.8,for=203.0.113.5;host=x;proto=https").getStatus());
        assertEquals(200, llamarConForwarded(f, "by=3.235.39.120;for=203.0.113.9;host=x;proto=https").getStatus());
    }

    @Test
    void forwardedAceptaIpv6ConCorchetesYPuerto() throws Exception {
        RateLimitFilter f = filtro(1, 300);
        assertEquals(200, llamarConForwarded(f, "for=\"[2001:db8::1]:4711\"").getStatus());
        assertEquals(429, llamarConForwarded(f, "for=\"[2001:db8::1]:9999\"").getStatus());
        assertEquals(200, llamarConForwarded(f, "for=\"[2001:db8::2]\"").getStatus());
    }

    private MockHttpServletResponse llamarConForwarded(RateLimitFilter f, String forwarded) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.setRemoteAddr("10.0.0.9");
        req.addHeader("Forwarded", forwarded);
        MockHttpServletResponse res = new MockHttpServletResponse();
        f.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void elRegistroDeTaxistaYElLoginWebCuentanComoAuth() throws Exception {
        RateLimitFilter f = filtro(1, 300);
        assertEquals(200, llamar(f, "POST", "/api/taxistas", "203.0.113.5").getStatus());
        assertEquals(429, llamar(f, "POST", "/api/taxistas", "203.0.113.5").getStatus());
        assertEquals(200, llamar(f, "POST", "/processLogin", "203.0.113.6").getStatus());
        assertEquals(429, llamar(f, "POST", "/processLogin", "203.0.113.6").getStatus());
        // consultar taxistas (GET) es del resto de la API, no de "auth"
        assertEquals(200, llamar(f, "GET", "/api/taxistas/disponibles", "203.0.113.5").getStatus());
    }

    @Test
    void laApiGeneralTieneUnLimiteMasAlto() throws Exception {
        RateLimitFilter f = filtro(10, 3);
        for (int i = 0; i < 3; i++) assertEquals(200, llamar(f, "GET", "/api/viajes/1", "203.0.113.5").getStatus());
        assertEquals(429, llamar(f, "GET", "/api/viajes/1", "203.0.113.5").getStatus());
    }

    @Test
    void laspaginasYRecursosEstaticosNoSeLimitan() throws Exception {
        RateLimitFilter f = filtro(1, 1);
        for (int i = 0; i < 20; i++) {
            assertEquals(200, llamar(f, "GET", "/css/app.css", "203.0.113.5").getStatus());
            assertEquals(200, llamar(f, "GET", "/dashboard", "203.0.113.5").getStatus());
        }
    }

    @Test
    void deshabilitadoNoLimitaNada() throws Exception {
        RateLimitFilter f = new RateLimitFilter(false, 1, 1, true, ahora::get);
        for (int i = 0; i < 5; i++) assertEquals(200, llamar(f, "POST", "/api/auth/login", "203.0.113.5").getStatus());
    }
}
