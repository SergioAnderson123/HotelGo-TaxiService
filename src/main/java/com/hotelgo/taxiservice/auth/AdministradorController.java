package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.common.ConflictException;
import com.hotelgo.taxiservice.common.FechaLimaSerializer;
import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import com.hotelgo.taxiservice.common.ValidadorTaxista;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.hotel.Hotel;
import com.hotelgo.taxiservice.hotel.HotelRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.annotation.JsonSerialize;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Cuentas de administrador de hotel, creadas por el Superadmin con una contraseña temporal.
 * El administrador la recibe por correo y debe cambiarla en su primer ingreso.
 * Solo accesible para el SUPERADMIN (ver WebSecurityConfig).
 */
@RestController
@RequestMapping("/api/administradores")
@RequiredArgsConstructor
public class AdministradorController {

    private final UsuarioRepository usuarioRepository;
    private final HotelRepository hotelRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final EmailService emailService;

    @Getter
    @Setter
    public static class CrearAdministradorRequest {
        @NotBlank(message = "Los nombres son obligatorios")
        @Pattern(regexp = ValidadorTaxista.REGEX_NOMBRE,
                message = "Los nombres solo pueden tener letras, espacios, apóstrofo o guion (2 a 60 caracteres)")
        private String nombres;

        @NotBlank(message = "Los apellidos son obligatorios")
        @Pattern(regexp = ValidadorTaxista.REGEX_NOMBRE,
                message = "Los apellidos solo pueden tener letras, espacios, apóstrofo o guion (2 a 60 caracteres)")
        private String apellidos;

        @NotBlank(message = "El correo electrónico es obligatorio")
        @Size(max = 150, message = "El correo electrónico es demasiado largo")
        @Pattern(regexp = ValidadorTaxista.REGEX_CORREO, message = "El correo electrónico no tiene un formato válido")
        private String correo;

        @Size(max = 20, message = "El teléfono es demasiado largo")
        @Pattern(regexp = "^(?:\\+?[0-9 ]{9,20})?$",
                message = "El teléfono solo puede tener números, espacios y un + inicial (9 a 15 dígitos)")
        private String telefono;

        /** ADMIN_HOTEL (por defecto) o SUPERADMIN. Un superadmin tiene acceso a todo el panel y no se asocia a un hotel. */
        private Rol rol;

        /** Hotel que administra (opcional, solo ADMIN_HOTEL). */
        private Long hotelId;

        /** Contraseña temporal escrita por el Superadmin; si va vacía el servidor genera una. */
        private String passwordTemporal;
    }

    @Getter
    @Setter
    public static class RestablecerRequest {
        private String passwordTemporal;
    }

    public record ActivoRequest(Boolean activo) {}

    public record AdministradorResponse(Long id, Rol rol, String nombres, String apellidos, String correo, String telefono,
                                        Long hotelId, String hotelNombre, boolean activo, boolean debeCambiarPassword,
                                        @JsonSerialize(using = FechaLimaSerializer.class) LocalDateTime fechaCreacion) {}

    /** Respuesta de crear / restablecer: incluye la contraseña temporal UNA sola vez, para que el Superadmin la vea. */
    public record AdministradorCreado(AdministradorResponse administrador, String passwordTemporal,
                                      boolean correoConfigurado) {}

    @GetMapping
    @Transactional(readOnly = true)
    public List<AdministradorResponse> listar() {
        return usuarioRepository.findByRolInOrderByFechaCreacionDesc(List.of(Rol.SUPERADMIN, Rol.ADMIN_HOTEL)).stream()
                .map(this::toResponse).toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<AdministradorCreado> crear(@Valid @RequestBody CrearAdministradorRequest r) {
        String correo = r.getCorreo().trim();
        if (usuarioRepository.findByCorreoIgnoreCase(correo).isPresent()) {
            throw new ConflictException("Ya existe una cuenta con ese correo electrónico");
        }
        if (r.getTelefono() != null && !r.getTelefono().isBlank()) {
            ValidadorTaxista.validarTelefono(r.getTelefono());
        }
        Rol rol = r.getRol() == null ? Rol.ADMIN_HOTEL : r.getRol();
        if (rol != Rol.ADMIN_HOTEL && rol != Rol.SUPERADMIN) {
            throw new IllegalArgumentException("El rol debe ser ADMIN_HOTEL o SUPERADMIN");
        }
        Hotel hotel = null;
        if (rol == Rol.ADMIN_HOTEL && r.getHotelId() != null) {
            hotel = hotelRepository.findById(r.getHotelId())
                    .orElseThrow(() -> new ResourceNotFoundException("Hotel no encontrado: " + r.getHotelId()));
        }
        String password = resolverPassword(r.getPasswordTemporal());

        Usuario u = new Usuario();
        u.setNombres(r.getNombres().trim());
        u.setApellidos(r.getApellidos().trim());
        u.setCorreo(correo);
        u.setTelefono(r.getTelefono() == null || r.getTelefono().isBlank() ? null : r.getTelefono().trim());
        u.setPasswordHash(passwordEncoder.encode(password));
        u.setRol(rol);
        u.setHotelId(hotel != null ? hotel.getId() : null);
        u.setActivo(true);
        u.setDebeCambiarPassword(true);
        u = usuarioRepository.save(u);

        emailService.enviarBienvenidaAdministrador(u, password, hotel != null ? hotel.getNombre() : null, false);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new AdministradorCreado(toResponse(u), password, emailService.correoConfigurado()));
    }

    /** El Superadmin crea una contraseña temporal nueva (el administrador olvidó la suya o no recibió el correo). */
    @PostMapping("/{id}/restablecer")
    @Transactional
    public AdministradorCreado restablecer(@PathVariable Long id, @RequestBody(required = false) RestablecerRequest r) {
        Usuario u = buscarAdministrador(id);
        String password = resolverPassword(r != null ? r.getPasswordTemporal() : null);
        u.setPasswordHash(passwordEncoder.encode(password));
        u.setDebeCambiarPassword(true);
        u = usuarioRepository.save(u);

        emailService.enviarBienvenidaAdministrador(u, password, nombreHotel(u), true);
        return new AdministradorCreado(toResponse(u), password, emailService.correoConfigurado());
    }

    @PatchMapping("/{id}/activo")
    @Transactional
    public AdministradorResponse cambiarActivo(@PathVariable Long id, @RequestBody ActivoRequest r) {
        if (r == null || r.activo() == null) {
            throw new IllegalArgumentException("Indica si la cuenta debe estar activa");
        }
        Usuario u = buscarAdministrador(id);
        if (!r.activo() && u.getRol() == Rol.SUPERADMIN && Boolean.TRUE.equals(u.getActivo())
                && usuarioRepository.countByRolAndActivo(Rol.SUPERADMIN, true) <= 1) {
            throw new ConflictException("No puedes desactivar al único superadmin activo");
        }
        u.setActivo(r.activo());
        return toResponse(usuarioRepository.save(u));
    }

    private Usuario buscarAdministrador(Long id) {
        return usuarioRepository.findById(id)
                .filter(u -> u.getRol() == Rol.ADMIN_HOTEL || u.getRol() == Rol.SUPERADMIN)
                .orElseThrow(() -> new ResourceNotFoundException("Administrador no encontrado: " + id));
    }

    private static String resolverPassword(String escrita) {
        if (escrita == null || escrita.isBlank()) {
            return PasswordTemporal.generar();
        }
        ValidadorTaxista.validarPassword(escrita);
        return escrita;
    }

    private String nombreHotel(Usuario u) {
        return u.getHotelId() == null ? null
                : hotelRepository.findById(u.getHotelId()).map(Hotel::getNombre).orElse(null);
    }

    private AdministradorResponse toResponse(Usuario u) {
        return new AdministradorResponse(u.getId(), u.getRol(), u.getNombres(), u.getApellidos(), u.getCorreo(), u.getTelefono(),
                u.getHotelId(), nombreHotel(u), Boolean.TRUE.equals(u.getActivo()),
                Boolean.TRUE.equals(u.getDebeCambiarPassword()), u.getFechaCreacion());
    }
}
