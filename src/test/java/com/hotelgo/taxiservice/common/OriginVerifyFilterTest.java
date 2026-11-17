package com.hotelgo.taxiservice.common;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

/** Solo se atienden las peticiones que pasaron por el API Gateway (cabecera secreta). */
class OriginVerifyFilterTest {

    private static MockHttpServletResponse llamar(String secreto, String cabecera) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/viajes");
        if (cabecera != null) req.addHeader(OriginVerifyFilter.CABECERA, cabecera);
        MockHttpServletResponse res = new MockHttpServletResponse();
        new OriginVerifyFilter(secreto).doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void conLaCabeceraCorrectaDejaPasar() throws Exception {
        assertEquals(200, llamar("s3creto", "s3creto").getStatus());
    }

    @Test
    void sinCabeceraOConCabeceraIncorrectaResponde403() throws Exception {
        MockHttpServletResponse sin = llamar("s3creto", null);
        assertEquals(403, sin.getStatus());
        assertTrue(sin.getContentAsString().contains("Acceso directo no permitido"));
        assertEquals(403, llamar("s3creto", "otro").getStatus());
        assertEquals(403, llamar("s3creto", "").getStatus());
    }

    @Test
    void sinSecretoConfiguradoNoExigeNada() throws Exception {
        assertEquals(200, llamar("", null).getStatus());
        assertEquals(200, llamar(null, null).getStatus());
    }

    @Test
    void laRespuestaBloqueadaNoLlegaALaAplicacion() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        MockFilterChain chain = new MockFilterChain();
        new OriginVerifyFilter("s3creto").doFilter(req, new MockHttpServletResponse(), chain);
        assertNull(chain.getRequest(), "la cadena no debe ejecutarse si se bloquea");
    }
}
