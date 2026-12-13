package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.hotel.Hotel;
import com.hotelgo.taxiservice.hotel.HotelRepository;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import com.hotelgo.taxiservice.viaje.Viaje;
import com.hotelgo.taxiservice.viaje.ViajeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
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
    private final TaxistaRepository taxistaRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    private HotelRepository hotelRepository;
    private ViajeRepository viajeRepository;

    @Autowired(required = false)
    public void setHotelRepository(HotelRepository hotelRepository) {
        this.hotelRepository = hotelRepository;
    }

    @Autowired(required = false)
    public void setViajeRepository(ViajeRepository viajeRepository) {
        this.viajeRepository = viajeRepository;
    }

    @Value("${ADMIN_EMAIL:superadmin@hotelgo.com}")
    private String adminEmail;

    /** Sin valor por defecto en el código: si no se define ADMIN_PASSWORD se genera una al azar. */
    @Value("${ADMIN_PASSWORD:}")
    private String adminPassword;

    /** true: al arrancar, deja la clave del superadmin (ADMIN_EMAIL) igual a ADMIN_PASSWORD. Usar una vez y quitarlo. */
    @Value("${ADMIN_RESET_PASSWORD:false}")
    private boolean resetPassword;

    @Override
    public void run(String... args) {
        restablecerClaveSiSePidio();
        completarVehiculosSeed();
        vincularHotelesEnViajes();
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

    /**
     * Recuperacion de acceso: con ADMIN_RESET_PASSWORD=true y ADMIN_PASSWORD definida, el superadmin de ADMIN_EMAIL
     * vuelve a tener esa clave (y queda activo). Solo lo puede pedir quien controla las variables del servidor.
     */
    void restablecerClaveSiSePidio() {
        if (!resetPassword) {
            return;
        }
        if (adminPassword == null || adminPassword.isBlank()) {
            System.out.println("ADMIN_RESET_PASSWORD=true pero ADMIN_PASSWORD esta vacia: no se cambio nada.");
            return;
        }
        usuarioRepository.findByCorreoIgnoreCase(adminEmail).filter(u -> u.getRol() == Rol.SUPERADMIN)
                .ifPresentOrElse(u -> {
                    u.setPasswordHash(passwordEncoder.encode(adminPassword));
                    u.setActivo(true);
                    u.setDebeCambiarPassword(false);
                    usuarioRepository.save(u);
                    System.out.println("Clave del superadmin " + adminEmail + " restablecida a ADMIN_PASSWORD. "
                            + "Quita ADMIN_RESET_PASSWORD de las variables del servidor.");
                }, () -> System.out.println("ADMIN_RESET_PASSWORD: no existe un superadmin con el correo " + adminEmail));
    }

    /** Completa marca, modelo y color en los taxistas del seed si la BD ya existia antes de la Fase 2. */
    private void completarVehiculosSeed() {
        completarSiFalta("V2C-452", "Toyota", "Corolla", "Blanco");
        completarSiFalta("T4X-101", "Hyundai", "Elantra", "Gris");
        completarSiFalta("ABC-999", "Kia", "Rio", "Negro");
    }

    private void completarSiFalta(String placa, String marca, String modelo, String color) {
        taxistaRepository.findByPlacaAuto(placa).ifPresent(t -> {
            if (t.getMarcaAuto() == null || t.getMarcaAuto().isBlank()) {
                t.setMarcaAuto(marca);
                t.setModeloAuto(modelo);
                t.setColorAuto(color);
                taxistaRepository.save(t);
            }
        });
    }

    /** Asocia hotel_id en los viajes anteriores a la Fase 5 a partir del nombre del hotel. */
    private void vincularHotelesEnViajes() {
        if (hotelRepository == null || viajeRepository == null) {
            return;
        }
        for (Viaje v : viajeRepository.findAll()) {
            if (v.getHotelId() == null && v.getHotelNombre() != null && !v.getHotelNombre().isBlank()) {
                hotelRepository.findByNombreIgnoreCase(v.getHotelNombre().trim())
                        .map(Hotel::getId)
                        .ifPresent(hid -> {
                            v.setHotelId(hid);
                            viajeRepository.save(v);
                        });
            }
        }
    }
}
