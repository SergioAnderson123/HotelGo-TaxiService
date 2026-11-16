package com.hotelgo.taxiservice.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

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

    @Value("${ADMIN_PASSWORD:Admin123!}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        if (usuarioRepository.existsByRol(Rol.SUPERADMIN)) {
            return;
        }
        Usuario u = new Usuario();
        u.setNombres("Super");
        u.setApellidos("Administrador");
        u.setCorreo(adminEmail);
        u.setPasswordHash(passwordEncoder.encode(adminPassword));
        u.setRol(Rol.SUPERADMIN);
        u.setActivo(true);
        usuarioRepository.save(u);
        System.out.println("Superadmin inicial creado: " + adminEmail);
    }
}
