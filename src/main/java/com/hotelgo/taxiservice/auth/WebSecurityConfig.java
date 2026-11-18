package com.hotelgo.taxiservice.auth;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.security.provisioning.UserDetailsManager;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.savedrequest.DefaultSavedRequest;

import javax.sql.DataSource;

/**
 * Configuracion personalizada de Spring Security:
 * - Autenticacion mediante JWT Bearer token (Authorization: Bearer <token>) para la app movil.
 * - Gestion de sesiones (Spring Session JDBC) y formulario de login para el portal web.
 */
@Configuration
@EnableWebSecurity
public class WebSecurityConfig {

    private final DataSource dataSource;
    private final UsuarioRepository usuarioRepository;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();

    @Value("${hotelgo.jwt.protect-all-api:true}")
    private boolean protectAllApi;

    public WebSecurityConfig(DataSource dataSource,
                             UsuarioRepository usuarioRepository,
                             JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.dataSource = dataSource;
        this.usuarioRepository = usuarioRepository;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    /**
     * Bean para encriptacion y verificacion de contraseñas mediante algoritmo BCrypt.
     */
    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Autenticacion por roles usando la base de datos MySQL (tabla usuarios).
     */
    @Bean
    public UserDetailsManager users(DataSource dataSource) {
        JdbcUserDetailsManager users = new JdbcUserDetailsManager(dataSource);
        String sql1 = "SELECT correo, password_hash, activo FROM usuarios WHERE correo = ?";
        // Sin filtrar por activo: una cuenta deshabilitada se carga con enabled=false (sql1) y Spring Security la rechaza
        // con DisabledException; si no tuviera roles, se confundiría con "usuario inexistente".
        String sql2 = "SELECT correo, rol FROM usuarios WHERE correo = ?";
        users.setUsersByUsernameQuery(sql1);
        users.setAuthoritiesByUsernameQuery(sql2);
        return users;
    }

    /**
     * Definicion del filtro de seguridad con soporte dual:
     * 1. JWT Bearer Token para consumo desde la aplicacion movil Android.
     * 2. Sesiones HTTP (Spring Session JDBC) para el panel web.
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {

        // Permitir solicitudes a la API REST (consumidas por la app movil) sin validar token CSRF web
        http.csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"));

        // Registrar el filtro JWT antes del filtro de usuario/contraseña tradicional
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        // Quien entró con una contraseña temporal solo puede cambiarla (o cerrar sesión)
        http.addFilterAfter(new CambioPasswordObligatorioFilter(), JwtAuthenticationFilter.class);

        // Respuestas JSON 401/403 para clientes de la API REST (/api/**) en lugar de redirecciones HTML
        http.exceptionHandling(ex -> ex
            .defaultAuthenticationEntryPointFor(
                (request, response, authException) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write(
                            "{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Autenticación requerida. Envía el header Authorization: Bearer <token>\"}"
                    );
                },
                request -> request.getRequestURI() != null && request.getRequestURI().startsWith("/api/")
            )
            .defaultAccessDeniedHandlerFor(
                (request, response, accessDeniedException) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write(
                            "{\"status\":403,\"error\":\"Forbidden\",\"message\":\"No tienes permisos para realizar esta operación\"}"
                    );
                },
                request -> request.getRequestURI() != null && request.getRequestURI().startsWith("/api/")
            )
        );

        // Configuracion del formulario de Login propio (Portal Web)
        http.formLogin(form -> form
            .loginPage("/login-admin")
            .loginProcessingUrl("/processLogin")
            .usernameParameter("correo")
            .passwordParameter("password")
            .failureHandler((request, response, exception) -> {
                // Cuenta deshabilitada por el Superadmin: se avisa con un mensaje propio en vez de "clave incorrecta"
                // Solo se revela que está deshabilitada a quien escribió la contraseña correcta
                boolean deshabilitada = false;
                if (exception instanceof DisabledException) {
                    String correo = request.getParameter("correo");
                    String clave = request.getParameter("password");
                    deshabilitada = correo != null && clave != null
                            && usuarioRepository.findByCorreoIgnoreCase(correo.trim())
                                    .map(u -> passwordEncoder().matches(clave, u.getPasswordHash())).orElse(false);
                }
                response.sendRedirect(deshabilitada ? "/login-admin?disabled" : "/login-admin?error");
            })
            .successHandler((request, response, authentication) -> {
                DefaultSavedRequest defaultSavedRequest =
                        (DefaultSavedRequest) request.getSession().getAttribute("SPRING_SECURITY_SAVED_REQUEST");
                HttpSession session = request.getSession();

                Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(authentication.getName()).orElse(null);
                if (usuario != null) {
                    session.setAttribute("usuario", usuario);
                    if (usuario.getRol() == Rol.SUPERADMIN) {
                        session.setAttribute(AuthController.SESSION_ADMIN, usuario.getId());
                    } else if (usuario.getRol() == Rol.ADMIN_HOTEL) {
                        session.setAttribute(AuthController.SESSION_HOTEL, usuario.getHotelId());
                    } else if (usuario.getRol() == Rol.TAXISTA) {
                        session.setAttribute(AuthController.SESSION_TAXISTA, usuario.getTaxistaId());
                    }
                    session.setAttribute(AuthController.SESSION_USUARIO, usuario.getId());
                    session.setAttribute(AuthController.SESSION_DEBE_CAMBIAR_PASSWORD,
                            Boolean.TRUE.equals(usuario.getDebeCambiarPassword()));
                }

                if (usuario != null && Boolean.TRUE.equals(usuario.getDebeCambiarPassword())) {
                    response.sendRedirect("/cambiar-password");
                } else if (defaultSavedRequest != null) {
                    String targetURL = defaultSavedRequest.getRedirectUrl();
                    redirectStrategy.sendRedirect(request, response, targetURL);
                } else {
                    String rol = "";
                    for (GrantedAuthority role : authentication.getAuthorities()) {
                        rol = role.getAuthority();
                        break;
                    }

                    if ("SUPERADMIN".equalsIgnoreCase(rol)) {
                        response.sendRedirect("/dashboard");
                    } else if ("ADMIN_HOTEL".equalsIgnoreCase(rol)) {
                        response.sendRedirect("/viajes");
                    } else if ("TAXISTA".equalsIgnoreCase(rol)) {
                        response.sendRedirect("/perfil-taxista");
                    } else {
                        response.sendRedirect("/");
                    }
                }
            })
            .permitAll()
        );

        // Configuracion del Logout integrado con Spring Session
        http.logout(logout -> logout
            .logoutUrl("/logout")
            .logoutSuccessUrl("/")
            .deleteCookies("JSESSIONID")
            .invalidateHttpSession(true)
            .permitAll()
        );

        // Proteccion de rutas segun rol y token JWT
        http.authorizeHttpRequests(auth -> {
            // Recursos estaticos web
            auth.requestMatchers("/index.css", "/js/**", "/images/**", "/img/**", "/css/**", "/rb/**", "/favicon.ico").permitAll();
            // Rutas web publicas
            auth.requestMatchers("/", "/landing", "/login", "/login-admin", "/processLogin", "/registro-taxista", "/email-preview/**").permitAll();
            // Endpoints de autenticacion y autoregistro en la API (siempre publicos)
            auth.requestMatchers("/api/auth/login", "/api/auth/login-admin", "/api/auth/firebase", "/api/auth/logout").permitAll();
            auth.requestMatchers(HttpMethod.POST, "/api/taxistas").permitAll();
            auth.requestMatchers(HttpMethod.GET, "/api/taxistas/uid/**", "/api/taxistas/firebase/**", "/api/taxistas/correo/**", "/api/taxistas/email/**").permitAll();

            // Endpoints de perfil propio del conductor/usuario autenticado (requieren Bearer JWT o sesion activa)
            auth.requestMatchers("/api/auth/me", "/api/taxistas/me", "/api/taxistas/mi-perfil", "/api/viajes/mis-viajes")
                .authenticated();

            // Cuentas de administrador: solo el Superadmin (siempre, aunque protect-all-api sea false)
            auth.requestMatchers("/api/administradores/**", "/api/administradores").hasAuthority("SUPERADMIN");
            auth.requestMatchers("/api/auth/cambiar-password", "/cambiar-password").authenticated();

            // Si hotelgo.jwt.protect-all-api=true, exigir autenticacion en todo el resto de /api/**
            if (protectAllApi) {
                // Operaciones de administracion: solo el Superadmin (sesion web o JWT de superadmin)
                auth.requestMatchers(HttpMethod.GET, "/api/taxistas", "/api/taxistas/documento/**").hasAuthority("SUPERADMIN");
                auth.requestMatchers(HttpMethod.PATCH, "/api/taxistas/*/estado", "/api/hoteles/*/estado").hasAuthority("SUPERADMIN");
                auth.requestMatchers(HttpMethod.PUT, "/api/configuracion").hasAuthority("SUPERADMIN");
                auth.requestMatchers(HttpMethod.PUT, "/api/taxistas/*").hasAnyAuthority("TAXISTA", "SUPERADMIN");
                auth.requestMatchers(HttpMethod.POST, "/api/hoteles").hasAuthority("SUPERADMIN");
                auth.requestMatchers(HttpMethod.POST, "/api/fotos/migrar").hasAuthority("SUPERADMIN");
                auth.requestMatchers("/api/**").authenticated();
            } else {
                auth.requestMatchers("/api/**").permitAll();
            }

            // Rutas web exclusivas para el Superadministrador y Admin de hotel
            auth.requestMatchers("/viajes").hasAnyAuthority("SUPERADMIN", "ADMIN_HOTEL");
            auth.requestMatchers("/dashboard", "/conductores", "/aprobaciones", "/consulta-conductor", "/administradores",
                    "/hoteles", "/configuracion", "/perfil")
                .hasAuthority("SUPERADMIN");
            // Rutas web para el Conductor
            auth.requestMatchers("/perfil-taxista").hasAnyAuthority("TAXISTA", "SUPERADMIN");
            // Cualquier otra solicitud
            auth.anyRequest().permitAll();
        });

        return http.build();
    }
}
