package com.hotelgo.taxiservice.auth;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    public static final String SESSION_ADMIN = "adminId";

    private final UsuarioRepository usuarioRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    public record LoginRequest(String correo, String password) {}

    /** Login del superadmin: valida correo y contraseña contra la tabla usuarios. */
    @PostMapping("/login-admin")
    public ResponseEntity<?> loginAdmin(@RequestBody LoginRequest req, HttpSession session) {
        Usuario u = (req.correo() == null || req.password() == null) ? null
                : usuarioRepository.findByCorreoIgnoreCase(req.correo().trim()).orElse(null);

        boolean ok = u != null
                && u.getRol() == Rol.SUPERADMIN
                && Boolean.TRUE.equals(u.getActivo())
                && passwordEncoder.matches(req.password(), u.getPasswordHash());

        if (!ok) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Correo o contraseña incorrectos."));
        }

        session.setAttribute(SESSION_ADMIN, u.getId());
        return ResponseEntity.ok(Map.of("message", "ok"));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpSession session) {
        session.invalidate();
        return ResponseEntity.ok(Map.of("message", "ok"));
    }
}
