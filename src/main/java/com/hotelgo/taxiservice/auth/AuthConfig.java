package com.hotelgo.taxiservice.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AuthConfig implements WebMvcConfigurer {

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Las páginas del panel solo se abren con sesión de superadmin; si no, redirige al login. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                    throws Exception {
                HttpSession session = request.getSession(false);
                if (session != null && session.getAttribute(AuthController.SESSION_ADMIN) != null) {
                    return true;
                }
                response.sendRedirect(request.getContextPath() + "/login-admin");
                return false;
            }
        }).addPathPatterns("/dashboard", "/conductores", "/aprobaciones", "/viajes", "/hoteles", "/configuracion", "/perfil");
    }
}
