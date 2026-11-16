package com.hotelgo.taxiservice.auth;

import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.security.provisioning.UserDetailsManager;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.savedrequest.DefaultSavedRequest;

import javax.sql.DataSource;

/**
 * Configuracion personalizada de Spring Security y gestion de sesiones (Spring Session JDBC).
 * Basada en los estandares de autenticacion por JDBC, roles y redireccion segun perfil.
 */
@Configuration
@EnableWebSecurity
public class WebSecurityConfig {

    private final DataSource dataSource;
    private final UsuarioRepository usuarioRepository;
    private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();

    public WebSecurityConfig(DataSource dataSource, UsuarioRepository usuarioRepository) {
        this.dataSource = dataSource;
        this.usuarioRepository = usuarioRepository;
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
     * sql1: obtiene usuario (correo), password_hash y estado activo.
     * sql2: obtiene el rol (SUPERADMIN o TAXISTA) asociado al correo.
     */
    @Bean
    public UserDetailsManager users(DataSource dataSource) {
        JdbcUserDetailsManager users = new JdbcUserDetailsManager(dataSource);
        String sql1 = "SELECT correo, password_hash, activo FROM usuarios WHERE correo = ?";
        String sql2 = "SELECT correo, rol FROM usuarios WHERE correo = ? AND activo = 1";
        users.setUsersByUsernameQuery(sql1);
        users.setAuthoritiesByUsernameQuery(sql2);
        return users;
    }

    /**
     * Definicion del filtro de seguridad, rutas protegidas por rol, formulario de login propio
     * y cierre de sesion con invalidacion en Spring Session.
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {

        // Permitir solicitudes a la API REST (consumidas por la app movil) sin validar token CSRF web
        http.csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"));

        // Configuracion del formulario de Login propio
        http.formLogin(form -> form
            .loginPage("/login-admin")
            .loginProcessingUrl("/processLogin")
            .usernameParameter("correo")
            .passwordParameter("password")
            .successHandler((request, response, authentication) -> {
                DefaultSavedRequest defaultSavedRequest =
                        (DefaultSavedRequest) request.getSession().getAttribute("SPRING_SECURITY_SAVED_REQUEST");
                HttpSession session = request.getSession();

                // Guardar la entidad Usuario en sesion
                Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(authentication.getName()).orElse(null);
                if (usuario != null) {
                    session.setAttribute("usuario", usuario);
                    if (usuario.getRol() == Rol.SUPERADMIN) {
                        session.setAttribute(AuthController.SESSION_ADMIN, usuario.getId());
                    } else if (usuario.getRol() == Rol.TAXISTA) {
                        session.setAttribute(AuthController.SESSION_TAXISTA, usuario.getTaxistaId());
                    }
                    session.setAttribute(AuthController.SESSION_USUARIO, usuario.getId());
                }

                // Redireccion inteligente: si venia de una pagina protegida o segun rol
                if (defaultSavedRequest != null) {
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
                    } else if ("TAXISTA".equalsIgnoreCase(rol)) {
                        response.sendRedirect("/perfil-taxista");
                    } else {
                        response.sendRedirect("/");
                    }
                }
            })
            .permitAll()
        );

        // Configuracion del Logout integrado con Spring Session (borra JSESSIONID e invalida sesion en BD)
        http.logout(logout -> logout
            .logoutUrl("/logout")
            .logoutSuccessUrl("/")
            .deleteCookies("JSESSIONID")
            .invalidateHttpSession(true)
            .permitAll()
        );

        // Proteccion de rutas segun rol
        http.authorizeHttpRequests(auth -> auth
            // Recursos estaticos web
            .requestMatchers("/index.css", "/js/**", "/images/**", "/css/**", "/favicon.ico").permitAll()
            // Rutas publicas
            .requestMatchers("/", "/landing", "/login", "/login-admin", "/processLogin", "/registro-taxista", "/email-preview/**").permitAll()
            // Endpoints API REST (abiertos para integracion con la app movil Android)
            .requestMatchers("/api/**").permitAll()
            // Rutas exclusivas para el Superadministrador
            .requestMatchers("/dashboard", "/conductores", "/aprobaciones", "/viajes", "/hoteles", "/configuracion", "/perfil").hasAuthority("SUPERADMIN")
            // Rutas para el Conductor
            .requestMatchers("/perfil-taxista").hasAnyAuthority("TAXISTA", "SUPERADMIN")
            // Cualquier otra solicitud
            .anyRequest().permitAll()
        );

        return http.build();
    }
}
