package com.hotelgo.taxiservice.auth;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    public static final String SESSION_ADMIN = "adminId";
    public static final String SESSION_TAXISTA = "taxistaId";
    public static final String SESSION_USUARIO = "usuarioId";

    private final UsuarioRepository usuarioRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    public record LoginRequest(String correo, String password) {}

    /** Login general: valida correo y contraseña tanto para Superadmin como para Taxistas. */
    @PostMapping("/login-admin")
    public ResponseEntity<?> loginAdmin(@RequestBody LoginRequest req, HttpSession session) {
        return procesarLogin(req, session);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req, HttpSession session) {
        return procesarLogin(req, session);
    }

    private ResponseEntity<?> procesarLogin(LoginRequest req, HttpSession session) {
        if (req.correo() == null || req.correo().isBlank() || req.password() == null || req.password().isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Por favor ingresa correo y contraseña."));
        }

        Usuario u = usuarioRepository.findByCorreoIgnoreCase(req.correo().trim()).orElse(null);

        boolean ok = u != null
                && Boolean.TRUE.equals(u.getActivo())
                && passwordEncoder.matches(req.password(), u.getPasswordHash());

        if (!ok) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Correo o contraseña incorrectos."));
        }

        session.setAttribute(SESSION_USUARIO, u.getId());

        Map<String, Object> res = new HashMap<>();
        res.put("message", "ok");
        res.put("rol", u.getRol().name());
        res.put("nombres", u.getNombres());

        if (u.getRol() == Rol.SUPERADMIN) {
            session.setAttribute(SESSION_ADMIN, u.getId());
            res.put("redirect", "/dashboard");
        } else if (u.getRol() == Rol.TAXISTA) {
            session.setAttribute(SESSION_TAXISTA, u.getTaxistaId());
            res.put("taxistaId", u.getTaxistaId());
            res.put("redirect", "/perfil-taxista");
        } else {
            res.put("redirect", "/landing");
        }

        return ResponseEntity.ok(res);
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpSession session) {
        session.invalidate();
        return ResponseEntity.ok(Map.of("message", "ok"));
    }
}
