package com.hotelgo.taxiservice.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;

/**
 * Detrás de API Gateway (HTTPS) la aplicación recibe las peticiones por HTTP con el host de la EC2, así que las
 * redirecciones absolutas de Spring Security irían a {@code http://IP:8080/...}. Si se define
 * {@code hotelgo.public-url} (variable PUBLIC_URL), el esquema, host y puerto públicos se usan al construir URLs.
 * Sin esa variable el filtro no hace nada (desarrollo local).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PublicUrlFilter extends OncePerRequestFilter {

    private final String scheme;
    private final String host;
    private final int port;

    public PublicUrlFilter(@Value("${hotelgo.public-url:}") String publicUrl) {
        if (publicUrl == null || publicUrl.isBlank()) {
            scheme = null;
            host = null;
            port = -1;
        } else {
            URI uri = URI.create(publicUrl.trim());
            scheme = uri.getScheme();
            host = uri.getHost();
            port = uri.getPort() != -1 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (host == null) {
            chain.doFilter(request, response);
            return;
        }
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public String getScheme() {
                return scheme;
            }

            @Override
            public String getServerName() {
                return host;
            }

            @Override
            public int getServerPort() {
                return port;
            }

            @Override
            public boolean isSecure() {
                return "https".equalsIgnoreCase(scheme);
            }

            @Override
            public StringBuffer getRequestURL() {
                StringBuffer url = new StringBuffer(scheme).append("://").append(host);
                boolean puertoPorDefecto = ("https".equalsIgnoreCase(scheme) && port == 443) || ("http".equalsIgnoreCase(scheme) && port == 80);
                if (!puertoPorDefecto) {
                    url.append(':').append(port);
                }
                return url.append(getRequestURI());
            }
        }, response);
    }
}
