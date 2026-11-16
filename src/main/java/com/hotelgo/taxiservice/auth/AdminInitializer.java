package com.hotelgo.taxiservice.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Si todavía no existe ningún superadmin en la BD, crea el inicial.
 * Credenciales configurables con ADMIN_EMAIL / ADMIN_PASSWORD (cámbialas en producción).
 */
@Component
@RequiredArgsConstructor
public class AdminInitializer implements CommandLineRunner {

    private final UsuarioRepository usuarioRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    @Value("${ADMIN_EMAIL:superadmin@hotelgo.com}")
    private String adminEmail;

    /** Sin valor por defecto en el código: si no se define ADMIN_PASSWORD se genera una al azar. */
    @Value("${ADMIN_PASSWORD:}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        if (usuarioRepository.existsByRol(Rol.SUPERADMIN)) {
            return;
        }
        String password = adminPassword;
        boolean generada = password == null || password.isBlank();
        if (generada) {
            byte[] random = new byte[12];
            new SecureRandom().nextBytes(random);
            password = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        }
        Usuario u = new Usuario();
        u.setNombres("Super");
        u.setApellidos("Administrador");
        u.setCorreo(adminEmail);
        u.setPasswordHash(passwordEncoder.encode(password));
        u.setRol(Rol.SUPERADMIN);
        u.setActivo(true);
        usuarioRepository.save(u);
        System.out.println("Superadmin inicial creado: " + adminEmail);
        if (generada) {
            System.out.println("ADMIN_PASSWORD no estaba definida. Contrasena temporal generada (cambiala): " + password);
        }
    }
}
