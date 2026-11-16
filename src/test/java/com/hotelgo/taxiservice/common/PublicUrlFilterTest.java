package com.hotelgo.taxiservice.common;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class PublicUrlFilterTest {

    private static HttpServletRequest pasar(String publicUrl) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/dashboard");
        req.setScheme("http");
        req.setServerName("35.173.39.26");
        req.setServerPort(8080);
        MockFilterChain chain = new MockFilterChain();
        new PublicUrlFilter(publicUrl).doFilter(req, new MockHttpServletResponse(), chain);
        return (HttpServletRequest) chain.getRequest();
    }

    @Test
    void conUrlPublicaReescribeEsquemaHostYPuerto() throws Exception {
        HttpServletRequest r = pasar("https://abc123.execute-api.us-east-1.amazonaws.com");
        assertEquals("https", r.getScheme());
        assertEquals("abc123.execute-api.us-east-1.amazonaws.com", r.getServerName());
        assertEquals(443, r.getServerPort());
        assertTrue(r.isSecure());
        assertEquals("https://abc123.execute-api.us-east-1.amazonaws.com/dashboard", r.getRequestURL().toString());
    }

    @Test
    void sinUrlPublicaNoCambiaNada() throws Exception {
        HttpServletRequest r = pasar("");
        assertEquals("http", r.getScheme());
        assertEquals("35.173.39.26", r.getServerName());
        assertEquals(8080, r.getServerPort());
        assertFalse(r.isSecure());
    }
}
