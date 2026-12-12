package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.auth.AuthController;
import com.hotelgo.taxiservice.auth.JwtAuthenticationFilter;
import com.hotelgo.taxiservice.auth.JwtService;
import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.taxista.dto.CalificacionRequest;
import com.hotelgo.taxiservice.taxista.dto.CalificacionResponse;
import com.hotelgo.taxiservice.taxista.dto.CambiarEstadoRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaActualizarRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaRegistroRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * API REST para la gestión de taxistas, consumida por la aplicación web
 * y por la aplicación móvil principal (autenticada con JWT Bearer token).
 */
@RestController
@RequestMapping("/api/taxistas")
public class TaxistaController {

    private final TaxistaService taxistaService;

    public TaxistaController(TaxistaService taxistaService) {
        this.taxistaService = taxistaService;
    }

    /** Autoregistro del taxista desde la aplicación web o móvil. Queda en estado PENDIENTE. */
    @PostMapping
    public ResponseEntity<TaxistaResponse> registrar(@Valid @RequestBody TaxistaRegistroRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(taxistaService.registrar(request));
    }

    /**
     * Obtiene los datos del taxista actualmente autenticado mediante
     * {@code Authorization: Bearer <token>} (app móvil) o {@link HttpSession} (web).
     * Soporta tanto {@code GET /api/taxistas/me} como {@code GET /api/taxistas/mi-perfil}.
     */
    @GetMapping({"/mi-perfil", "/me"})
    public ResponseEntity<?> miPerfil(HttpSession session) {
        Optional<Long> taxistaIdOpt = JwtAuthenticationFilter.obtenerTaxistaIdAutenticado(session);
        if (taxistaIdOpt.isPresent()) {
            return ResponseEntity.ok(taxistaService.obtener(taxistaIdOpt.get()));
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                        "status", 401,
                        "error", "Unauthorized",
                        "message", "Autenticación requerida. Envía el header Authorization: Bearer <token>"
                ));
    }

    /**
     * Actualiza los datos personales y del vehículo del taxista actualmente autenticado
     * mediante {@code Authorization: Bearer <token>} o sesión web.
     */
    @PutMapping({"/mi-perfil", "/me"})
    public ResponseEntity<?> actualizarMiPerfil(@Valid @RequestBody TaxistaActualizarRequest request,
                                                HttpSession session) {
        Optional<Long> taxistaIdOpt = JwtAuthenticationFilter.obtenerTaxistaIdAutenticado(session);
        if (taxistaIdOpt.isPresent()) {
            return ResponseEntity.ok(taxistaService.actualizar(taxistaIdOpt.get(), request));
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                        "status", 401,
                        "error", "Unauthorized",
                        "message", "Autenticación requerida. Envía el header Authorization: Bearer <token>"
                ));
    }

    /** Obtiene los datos completos de un taxista por su ID. */
    @GetMapping("/{id}")
    public TaxistaResponse obtener(@PathVariable Long id) {
        return taxistaService.obtener(id);
    }

    /** Consulta el perfil y estado de un taxista por su número de documento. */
    @GetMapping("/documento/{numeroDocumento}")
    public TaxistaResponse buscarPorDocumento(@PathVariable String numeroDocumento) {
        return taxistaService.buscarPorDocumento(numeroDocumento);
    }

    /**
     * Consulta el perfil y estado de aprobación ({@code HABILITADO}, {@code PENDIENTE} o {@code DESHABILITADO})
     * de un taxista a partir de su UID de Firebase Authentication.
     * Usado por la aplicación móvil inmediatamente después de iniciar sesión en Firebase Auth.
     */
    @GetMapping({"/uid/{firebaseUid}", "/firebase/{firebaseUid}"})
    public TaxistaResponse buscarPorFirebaseUid(@PathVariable String firebaseUid) {
        return taxistaService.buscarPorFirebaseUid(firebaseUid);
    }

    /**
     * Consulta el perfil y estado de aprobación de un taxista por su correo electrónico.
     * Si se envía el parámetro opcional {@code ?firebaseUid=...}, vincula el UID al taxista si aún no lo tenía.
     */
    @GetMapping({"/correo/{correo}", "/email/{correo}"})
    public TaxistaResponse buscarPorCorreo(@PathVariable String correo,
                                           @RequestParam(required = false) String firebaseUid) {
        return taxistaService.buscarPorCorreo(correo, firebaseUid);
    }

    /** Actualización de información personal y del vehículo del taxista. */
    @PutMapping("/{id}")
    public TaxistaResponse actualizar(@PathVariable Long id,
                                      @Valid @RequestBody TaxistaActualizarRequest request,
                                      HttpSession session) {
        Optional<JwtService.JwtClaims> claims = JwtAuthenticationFilter.obtenerClaimsActuales();
        if (claims.isPresent()) {
            if (claims.get().rol() == Rol.CLIENTE) {
                throw new ForbiddenException("Un huesped no puede modificar el perfil de un taxista");
            }
            if (claims.get().rol() == Rol.TAXISTA && !id.equals(claims.get().taxistaId())) {
                throw new ForbiddenException("Un taxista solo puede modificar su propio perfil");
            }
        } else if (session != null && session.getAttribute(AuthController.SESSION_ADMIN) == null) {
            Optional<Long> taxistaSesion = JwtAuthenticationFilter.obtenerTaxistaIdAutenticado(session);
            if (taxistaSesion.isPresent() && !id.equals(taxistaSesion.get())) {
                throw new ForbiddenException("Un taxista solo puede modificar su propio perfil");
            }
        }
        return taxistaService.actualizar(id, request);
    }

    /** Listado de TODOS los taxistas para el panel de administración y evaluación. */
    @GetMapping
    public List<TaxistaResponse> listarTodos() {
        return taxistaService.listarTodos();
    }

    /** Usado por la app móvil para listar taxistas habilitados y disponibles. */
    @GetMapping("/disponibles")
    public List<TaxistaResponse> listarDisponibles() {
        return taxistaService.listarDisponibles();
    }

    /** El Superadmin evalúa y habilita o deshabilita a un taxista. */
    @PatchMapping("/{id}/estado")
    public TaxistaResponse cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambiarEstadoRequest request) {
        Optional<JwtService.JwtClaims> claims = JwtAuthenticationFilter.obtenerClaimsActuales();
        if (claims.isPresent() && claims.get().rol() != Rol.SUPERADMIN) {
            throw new ForbiddenException("Solo el Superadmin puede habilitar o deshabilitar taxistas");
        }
        return taxistaService.cambiarEstado(id, request.getEstado());
    }

    /**
     * Comentarios y puntajes que recibió el taxista, el más reciente primero. Solo los ve el propio taxista
     * o el Superadmin; un huésped no.
     */
    @GetMapping("/{id}/calificaciones")
    public List<CalificacionResponse> listarCalificaciones(@PathVariable Long id) {
        Optional<JwtService.JwtClaims> claims = JwtAuthenticationFilter.obtenerClaimsActuales();
        if (claims.isPresent()) {
            Rol rol = claims.get().rol();
            if (rol == Rol.CLIENTE) {
                throw new ForbiddenException("Un huesped no puede ver las calificaciones de un taxista");
            }
            if (rol == Rol.TAXISTA && !id.equals(claims.get().taxistaId())) {
                throw new ForbiddenException("Un taxista solo puede ver sus propias calificaciones");
            }
        }
        return taxistaService.listarCalificaciones(id);
    }

    /** La app móvil registra la calificación que el cliente dejó al taxista. */
    @PostMapping("/{id}/calificaciones")
    public ResponseEntity<Void> calificar(@PathVariable Long id, @Valid @RequestBody CalificacionRequest request) {
        Optional<JwtService.JwtClaims> claims = JwtAuthenticationFilter.obtenerClaimsActuales();
        if (claims.isPresent() && claims.get().rol() == Rol.TAXISTA) {
            throw new ForbiddenException("Un taxista no puede calificar");
        }
        String uidHuesped = claims.filter(c -> c.rol() == Rol.CLIENTE)
                .map(c -> c.firebaseUid() != null ? c.firebaseUid() : "").orElse(null);
        taxistaService.calificar(id, request, uidHuesped);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
