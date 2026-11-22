package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    public static final String SESSION_ADMIN = "adminId";
    public static final String SESSION_TAXISTA = "taxistaId";
    public static final String SESSION_HOTEL = "hotelId";
    public static final String SESSION_USUARIO = "usuarioId";
    /** Boolean en la sesión web: true mientras el usuario deba cambiar su contraseña temporal. */
    public static final String SESSION_DEBE_CAMBIAR_PASSWORD = "debeCambiarPassword";

    private final UsuarioRepository usuarioRepository;
    private final TaxistaRepository taxistaRepository;
    private final TaxistaService taxistaService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final FirebaseTokenService firebaseTokenService;
    private final FirebaseAdminService firebaseAdminService;

    /**
     * Acepta tanto "correo" como "correoElectronico" para máxima compatibilidad con la app móvil.
     */
    public record LoginRequest(String correo, String correoElectronico, String password, String firebaseUid) {
        public String correoEfectivo() {
            if (correo != null && !correo.isBlank()) {
                return correo.trim();
            }
            if (correoElectronico != null && !correoElectronico.isBlank()) {
                return correoElectronico.trim();
            }
            return null;
        }
    }

    /**
     * Endpoint para la App Móvil tras autenticar al taxista en Firebase Authentication.
     * La identidad sale del ID token de Firebase enviado en {@code Authorization: Bearer <idToken>}, que se
     * verifica en el servidor; el {@code firebaseUid} y el {@code correo} del body ya NO se aceptan como prueba
     * de identidad. Devuelve el estado de aprobación ({@code HABILITADO}), el perfil y un token JWT Bearer.
     */
    @PostMapping("/firebase")
    // Sin @RequestBody: la identidad sale solo del header Authorization. La app envia este POST sin cuerpo y un
    // @RequestBody (aunque sea opcional) provocaba 415 Unsupported Media Type segun el Content-Type recibido.
    public ResponseEntity<?> loginFirebase(HttpSession session, HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        String idToken = authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)
                ? authHeader.substring(7).trim() : null;
        Optional<FirebaseTokenService.FirebaseIdentity> identidad = firebaseTokenService.verificar(idToken);
        if (identidad.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Envía un ID token de Firebase válido en Authorization: Bearer <idToken>."));
        }
        String uid = identidad.get().uid();
        // El correo solo vale como identificador si Firebase lo marcó como verificado
        String email = identidad.get().emailVerified() ? identidad.get().email() : null;

        Taxista taxista = null;
        if (uid != null) {
            taxista = taxistaRepository.findByFirebaseUid(uid).orElse(null);
        }
        if (taxista == null && email != null) {
            taxista = taxistaRepository.findByCorreoElectronicoIgnoreCase(email).orElse(null);
            if (taxista != null && uid != null && (taxista.getFirebaseUid() == null || taxista.getFirebaseUid().isBlank())) {
                taxista.setFirebaseUid(uid);
                taxista = taxistaRepository.save(taxista);
            }
        }

        if (taxista == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "No se encontró ningún taxista registrado con esa cuenta de Firebase."));
        }

        final String correoTaxista = taxista.getCorreoElectronico();
        Usuario u = usuarioRepository.findByTaxistaId(taxista.getId())
                .or(() -> usuarioRepository.findByCorreoIgnoreCase(correoTaxista))
                .orElse(null);

        if (u == null) {
            u = new Usuario();
            u.setNombres(taxista.getNombres());
            u.setApellidos(taxista.getApellidos());
            u.setCorreo(taxista.getCorreoElectronico());
            u.setTelefono(taxista.getTelefono());
            u.setPasswordHash(taxista.getPasswordHash() != null
                    ? taxista.getPasswordHash()
                    : passwordEncoder.encode(UUID.randomUUID().toString()));
            u.setRol(Rol.TAXISTA);
            u.setTaxistaId(taxista.getId());
            u.setActivo(true);
            u = usuarioRepository.save(u);
        }

        TaxistaResponse perfil = taxistaService.toResponse(taxista);
        boolean habilitado = taxista.getEstado() == EstadoTaxista.HABILITADO;

        session.setAttribute(SESSION_USUARIO, u.getId());
        session.setAttribute(SESSION_TAXISTA, taxista.getId());
        session.setAttribute("usuario", u);

        String token = jwtService.generarToken(u);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("message", habilitado ? "ok" : "Taxista aún no habilitado por el Superadmin");
        res.put("habilitado", habilitado);
        res.put("estado", taxista.getEstado().name());
        res.put("firebaseUid", taxista.getFirebaseUid());
        res.put("taxistaId", taxista.getId());
        res.put("usuarioId", u.getId());
        res.put("rol", u.getRol().name());
        res.put("nombres", taxista.getNombres());
        res.put("apellidos", taxista.getApellidos());
        res.put("correo", taxista.getCorreoElectronico());
        res.put("token", token);
        res.put("tokenType", "Bearer");
        res.put("expiresIn", jwtService.getExpirationSeconds());
        res.put("perfil", perfil);

        return ResponseEntity.ok(res);
    }

    /** Login general: valida correo y contraseña y devuelve un token JWT Bearer además de iniciar sesión. */
    @PostMapping("/login-admin")
    public ResponseEntity<?> loginAdmin(@RequestBody LoginRequest req, HttpSession session) {
        return procesarLogin(req, session);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req, HttpSession session) {
        return procesarLogin(req, session);
    }

    private ResponseEntity<?> procesarLogin(LoginRequest req, HttpSession session) {
        String email = req != null ? req.correoEfectivo() : null;
        if (email == null || req.password() == null || req.password().isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Por favor ingresa correo y contraseña."));
        }

        Usuario u = usuarioRepository.findByCorreoIgnoreCase(email).orElse(null);

        // Si el taxista fue insertado en la tabla 'taxistas' con password_hash pero aún no tiene fila en 'usuarios', sincronizarlo
        if (u == null) {
            Taxista t = taxistaRepository.findByCorreoElectronico(email).orElse(null);
            if (t != null && t.getPasswordHash() != null && passwordEncoder.matches(req.password(), t.getPasswordHash())) {
                u = new Usuario();
                u.setNombres(t.getNombres());
                u.setApellidos(t.getApellidos());
                u.setCorreo(t.getCorreoElectronico());
                u.setTelefono(t.getTelefono());
                u.setPasswordHash(t.getPasswordHash());
                u.setRol(Rol.TAXISTA);
                u.setTaxistaId(t.getId());
                u.setActivo(true);
                u = usuarioRepository.save(u);
            }
        } else if (u.getRol() == Rol.TAXISTA && u.getTaxistaId() == null) {
            Taxista t = taxistaRepository.findByCorreoElectronico(email).orElse(null);
            if (t != null) {
                u.setTaxistaId(t.getId());
                u = usuarioRepository.save(u);
            }
        }

        boolean passwordCorrecta = u != null && passwordEncoder.matches(req.password(), u.getPasswordHash());
        if (passwordCorrecta && !Boolean.TRUE.equals(u.getActivo())) {
            // Solo se revela que está deshabilitada a quien conoce la contraseña
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Tu cuenta está deshabilitada. Comunícate con la administración."));
        }
        boolean ok = passwordCorrecta && Boolean.TRUE.equals(u.getActivo());

        if (!ok) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Correo o contraseña incorrectos."));
        }

        session.setAttribute(SESSION_USUARIO, u.getId());
        session.setAttribute("usuario", u);
        session.setAttribute(SESSION_DEBE_CAMBIAR_PASSWORD, Boolean.TRUE.equals(u.getDebeCambiarPassword()));

        String token = jwtService.generarToken(u);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("message", "ok");
        res.put("debeCambiarPassword", Boolean.TRUE.equals(u.getDebeCambiarPassword()));
        res.put("token", token);
        res.put("tokenType", "Bearer");
        res.put("expiresIn", jwtService.getExpirationSeconds());
        res.put("usuarioId", u.getId());
        res.put("rol", u.getRol().name());
        res.put("nombres", u.getNombres());
        res.put("apellidos", u.getApellidos());
        res.put("correo", u.getCorreo());

        if (u.getRol() == Rol.SUPERADMIN) {
            session.setAttribute(SESSION_ADMIN, u.getId());
            res.put("redirect", "/dashboard");
        } else if (u.getRol() == Rol.ADMIN_HOTEL) {
            session.setAttribute(SESSION_HOTEL, u.getHotelId());
            res.put("hotelId", u.getHotelId());
            res.put("redirect", "/viajes");
        } else if (u.getRol() == Rol.TAXISTA) {
            session.setAttribute(SESSION_TAXISTA, u.getTaxistaId());
            res.put("taxistaId", u.getTaxistaId());
            res.put("redirect", "/perfil-taxista");
            agregarSesionFirebase(res, u);
        } else {
            res.put("redirect", "/landing");
        }

        return ResponseEntity.ok(res);
    }

    /**
     * Una sola contraseña (la de MySQL) y sesión real de Firebase en la app: si el taxista está HABILITADO se firma
     * un Custom Token de Firebase que la app canjea con signInWithCustomToken. Un taxista PENDIENTE o DESHABILITADO
     * sigue pudiendo entrar a la web (perfil), pero no recibe firebaseToken: la app lee {@code habilitado}/{@code estado}.
     * El uid queda guardado en taxistas.firebase_uid para que /api/auth/firebase y los roles lo reconozcan sin correo.
     */
    private void agregarSesionFirebase(Map<String, Object> res, Usuario u) {
        Taxista taxista = u.getTaxistaId() != null ? taxistaRepository.findById(u.getTaxistaId()).orElse(null) : null;
        if (taxista == null) {
            return;
        }
        boolean habilitado = taxista.getEstado() == EstadoTaxista.HABILITADO;
        res.put("estado", taxista.getEstado().name());
        res.put("habilitado", habilitado);
        if (!habilitado || !firebaseAdminService.habilitado()) {
            return;
        }
        String uid = taxista.getFirebaseUid() != null && !taxista.getFirebaseUid().isBlank()
                ? taxista.getFirebaseUid()
                : "taxista_" + taxista.getId();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("role", "taxista");
        claims.put("taxistaId", taxista.getId());
        firebaseAdminService.crearCustomToken(uid, claims).ifPresent(firebaseToken -> {
            if (!uid.equals(taxista.getFirebaseUid())) {
                taxista.setFirebaseUid(uid);
                taxistaRepository.save(taxista);
            }
            res.put("firebaseToken", firebaseToken);
            res.put("firebaseUid", uid);
        });
    }

    /**
     * Devuelve la información del usuario actualmente autenticado (mediante header Authorization: Bearer <token>
     * o sesión web). Si es un taxista, incluye también su objeto de perfil completo.
     */
    @GetMapping("/me")
    public ResponseEntity<?> me(HttpSession session) {
        Optional<JwtService.JwtClaims> claimsOpt = JwtAuthenticationFilter.obtenerClaimsActuales();
        if (claimsOpt.isPresent()) {
            JwtService.JwtClaims claims = claimsOpt.get();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("usuarioId", claims.usuarioId());
            data.put("correo", claims.correo());
            data.put("nombres", claims.nombres());
            data.put("rol", claims.rol().name());
            data.put("taxistaId", claims.taxistaId());
            data.put("hotelId", claims.hotelId());
            if (claims.taxistaId() != null) {
                data.put("perfil", taxistaService.obtener(claims.taxistaId()));
            }
            return ResponseEntity.ok(data);
        }

        if (session != null && session.getAttribute(SESSION_USUARIO) instanceof Long usuarioId) {
            Usuario u = usuarioRepository.findById(usuarioId).orElse(null);
            if (u != null) {
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("usuarioId", u.getId());
                data.put("correo", u.getCorreo());
                data.put("nombres", u.getNombres());
                data.put("rol", u.getRol().name());
                data.put("taxistaId", u.getTaxistaId());
                data.put("hotelId", u.getHotelId());
                if (u.getTaxistaId() != null) {
                    data.put("perfil", taxistaService.obtener(u.getTaxistaId()));
                }
                return ResponseEntity.ok(data);
            }
        }

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                        "status", 401,
                        "error", "Unauthorized",
                        "message", "Token Bearer inválido, expirado o no proporcionado"
                ));
    }

    public record CambiarPasswordRequest(String passwordActual, String passwordNueva) {}

    /**
     * Cambio de contraseña del usuario autenticado (administradores y superadmin). Es lo que se exige en el primer
     * ingreso con una contraseña temporal. Los taxistas usan la contraseña de Firebase y la cambian desde la app.
     */
    @PostMapping("/cambiar-password")
    public ResponseEntity<?> cambiarPassword(@RequestBody CambiarPasswordRequest req, HttpSession session) {
        Long usuarioId = JwtAuthenticationFilter.obtenerClaimsActuales().map(JwtService.JwtClaims::usuarioId)
                .orElseGet(() -> session != null && session.getAttribute(SESSION_USUARIO) instanceof Long id ? id : null);
        Usuario u = usuarioId == null ? null : usuarioRepository.findById(usuarioId).orElse(null);
        if (u == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Inicia sesión para cambiar tu contraseña."));
        }
        if (u.getRol() == Rol.TAXISTA) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Los conductores cambian su contraseña desde la aplicación móvil."));
        }
        if (req == null || req.passwordActual() == null || req.passwordNueva() == null
                || !passwordEncoder.matches(req.passwordActual(), u.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("message", "La contraseña actual no es correcta."));
        }
        try {
            com.hotelgo.taxiservice.common.ValidadorTaxista.validarPassword(req.passwordNueva());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
        if (req.passwordNueva().equals(req.passwordActual())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "La contraseña nueva debe ser distinta de la temporal."));
        }
        u.setPasswordHash(passwordEncoder.encode(req.passwordNueva()));
        u.setDebeCambiarPassword(false);
        u = usuarioRepository.save(u);
        if (session != null) {
            session.setAttribute("usuario", u);
            session.setAttribute(SESSION_DEBE_CAMBIAR_PASSWORD, Boolean.FALSE);
        }
        String destino = u.getRol() == Rol.SUPERADMIN ? "/dashboard" : "/viajes";
        return ResponseEntity.ok(Map.of("message", "ok", "redirect", destino));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpSession session) {
        session.invalidate();
        return ResponseEntity.ok(Map.of("message", "ok"));
    }
}
