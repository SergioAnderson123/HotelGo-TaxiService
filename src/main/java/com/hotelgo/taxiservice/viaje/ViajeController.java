package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.auth.AuthController;
import com.hotelgo.taxiservice.auth.JwtAuthenticationFilter;
import com.hotelgo.taxiservice.auth.JwtService;
import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.viaje.dto.AccionTaxistaRequest;
import com.hotelgo.taxiservice.viaje.dto.SolicitarViajeRequest;
import com.hotelgo.taxiservice.viaje.dto.ViajeResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * API REST del servicio de taxi consumida por la app móvil (hotel/cliente y taxista)
 * y por el panel web. Ver docs/API.md para el contrato completo.
 */
@RestController
@RequestMapping("/api/viajes")
public class ViajeController {

    private final ViajeService viajeService;

    public ViajeController(ViajeService viajeService) {
        this.viajeService = viajeService;
    }

    /** La app móvil solicita el taxi gratuito al aeropuerto (queda SOLICITADO). */
    @PostMapping
    public ResponseEntity<ViajeResponse> solicitar(@Valid @RequestBody SolicitarViajeRequest request) {
        String uid = JwtAuthenticationFilter.obtenerClaimsActuales().map(JwtService.JwtClaims::firebaseUid).orElse(null);
        return ResponseEntity.status(HttpStatus.CREATED).body(viajeService.solicitar(request, uid));
    }

    /**
     * Listado general. {@code ?estado=SOLICITADO} da los pedidos que los taxistas pueden
     * aceptar; {@code ?taxistaId=} da los servicios de un taxista; {@code ?hotelId=} da los de un hotel.
     */
    public List<ViajeResponse> listar(EstadoViaje estado, Long taxistaId, HttpSession session) {
        return listar(estado, taxistaId, null, session);
    }

    @GetMapping
    public List<ViajeResponse> listar(@RequestParam(required = false) EstadoViaje estado,
                                      @RequestParam(required = false) Long taxistaId,
                                      @RequestParam(required = false) Long hotelId,
                                      HttpSession session) {
        Optional<String> clienteUid = uidDeHuesped();
        if (clienteUid.isPresent()) {
            // Un huesped solo ve sus propios servicios, sin importar los filtros que envie
            return viajeService.listarDeCliente(clienteUid.get(), estado);
        }
        Optional<Long> conductorId = taxistaIdDeConductor(session);
        if (conductorId.isPresent()) {
            return viajeService.listarParaTaxista(conductorId.get(), estado, taxistaId);
        }
        if (esAdminHotel(session)) {
            return viajeService.listarParaHotel(hotelIdDeAdminHotel(session).orElse(null), estado, hotelId);
        }
        if (hotelId != null) {
            return viajeService.listarPorHotel(hotelId, estado);
        }
        return viajeService.listar(estado, taxistaId);
    }

    /**
     * Lista los viajes del taxista actualmente autenticado mediante Bearer JWT token o sesión web.
     */
    @GetMapping("/mis-viajes")
    public ResponseEntity<?> misViajes(@RequestParam(required = false) EstadoViaje estado,
                                       HttpSession session) {
        Optional<Long> taxistaIdOpt = JwtAuthenticationFilter.obtenerTaxistaIdAutenticado(session);
        if (taxistaIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of(
                            "status", 401,
                            "error", "Unauthorized",
                            "message", "Autenticación requerida. Envía el header Authorization: Bearer <token>"
                    ));
        }
        return ResponseEntity.ok(viajeService.listar(estado, taxistaIdOpt.get()));
    }

    /** Estado del servicio, datos del taxista asignado y su última ubicación. */
    @GetMapping("/{id}")
    public ViajeResponse obtener(@PathVariable Long id, HttpSession session) {
        uidDeHuesped().ifPresent(uid -> viajeService.verificarDueno(id, uid));
        taxistaIdDeConductor(session).ifPresent(tid -> viajeService.verificarAccesoTaxista(id, tid));
        if (esAdminHotel(session)) {
            viajeService.verificarAccesoHotel(id, hotelIdDeAdminHotel(session).orElse(null));
        }
        return viajeService.obtener(id);
    }

    @PostMapping("/{id}/aceptar")
    public ViajeResponse aceptar(@PathVariable Long id,
                                 @Valid @RequestBody(required = false) AccionTaxistaRequest.Aceptar request,
                                 HttpSession session) {
        AccionTaxistaRequest.Aceptar req = request != null ? request : new AccionTaxistaRequest.Aceptar();
        req.setTaxistaId(resolverTaxistaId(req.getTaxistaId(), session));
        return viajeService.aceptar(id, req);
    }

    @PatchMapping("/{id}/estado")
    public ViajeResponse cambiarEstado(@PathVariable Long id,
                                       @Valid @RequestBody AccionTaxistaRequest.CambiarEstado request,
                                       HttpSession session) {
        request.setTaxistaId(resolverTaxistaId(request.getTaxistaId(), session));
        return viajeService.cambiarEstado(id, request);
    }

    @PutMapping("/{id}/ubicacion")
    public ViajeResponse actualizarUbicacion(@PathVariable Long id,
                                             @Valid @RequestBody AccionTaxistaRequest.Ubicacion request,
                                             HttpSession session) {
        request.setTaxistaId(resolverTaxistaId(request.getTaxistaId(), session));
        return viajeService.actualizarUbicacion(id, request);
    }

    @PostMapping("/{id}/finalizar")
    public ViajeResponse finalizar(@PathVariable Long id,
                                   @Valid @RequestBody AccionTaxistaRequest.Finalizar request,
                                   HttpSession session) {
        request.setTaxistaId(resolverTaxistaId(request.getTaxistaId(), session));
        return viajeService.finalizar(id, request);
    }

    @PostMapping("/{id}/cancelar")
    public ViajeResponse cancelar(@PathVariable Long id, HttpSession session) {
        if (taxistaIdDeConductor(session).isPresent()) {
            throw new ForbiddenException("Un taxista no puede cancelar el servicio del huesped");
        }
        uidDeHuesped().ifPresent(uid -> viajeService.verificarDueno(id, uid));
        if (esAdminHotel(session)) {
            viajeService.verificarAccesoHotel(id, hotelIdDeAdminHotel(session).orElse(null));
        }
        return viajeService.cancelar(id);
    }

    /** UID de Firebase si quien llama es un huesped (rol CLIENTE); vacio para taxistas, superadmin y panel web. */
    private Optional<String> uidDeHuesped() {
        return JwtAuthenticationFilter.obtenerClaimsActuales()
                .filter(c -> c.rol() == Rol.CLIENTE)
                .map(c -> c.firebaseUid() != null ? c.firebaseUid() : "");
    }

    /** ID del taxista si quien llama tiene rol TAXISTA (por token o sesion web); vacio para huespedes y superadmin. */
    private Optional<Long> taxistaIdDeConductor(HttpSession session) {
        Optional<JwtService.JwtClaims> claimsOpt = JwtAuthenticationFilter.obtenerClaimsActuales();
        if (claimsOpt.isPresent()) {
            return claimsOpt.filter(c -> c.rol() == Rol.TAXISTA && c.taxistaId() != null)
                    .map(JwtService.JwtClaims::taxistaId);
        }
        if (session != null && session.getAttribute(AuthController.SESSION_ADMIN) == null) {
            return JwtAuthenticationFilter.obtenerTaxistaIdAutenticado(session);
        }
        return Optional.empty();
    }

    /** true si quien llama tiene rol ADMIN_HOTEL (por token o sesion web). */
    private boolean esAdminHotel(HttpSession session) {
        Optional<JwtService.JwtClaims> claimsOpt = JwtAuthenticationFilter.obtenerClaimsActuales();
        if (claimsOpt.isPresent()) {
            return claimsOpt.get().rol() == Rol.ADMIN_HOTEL;
        }
        if (session != null && session.getAttribute(AuthController.SESSION_ADMIN) == null) {
            if (session.getAttribute(AuthController.SESSION_HOTEL) instanceof Long) {
                return true;
            }
            if (session.getAttribute("usuario") instanceof com.hotelgo.taxiservice.auth.Usuario u) {
                return u.getRol() == Rol.ADMIN_HOTEL;
            }
        }
        return false;
    }

    /** ID del hotel asociado cuando quien llama tiene rol ADMIN_HOTEL. */
    private Optional<Long> hotelIdDeAdminHotel(HttpSession session) {
        return JwtAuthenticationFilter.obtenerHotelIdAutenticado(session);
    }

    /**
     * Resuelve el {@code taxistaId} a partir del token JWT Bearer (o sesión) y valida que,
     * si también se envió en el body, coincida con el conductor autenticado.
     */
    private Long resolverTaxistaId(Long bodyTaxistaId, HttpSession session) {
        Optional<JwtService.JwtClaims> claimsOpt = JwtAuthenticationFilter.obtenerClaimsActuales();
        if ((claimsOpt.isPresent() && (claimsOpt.get().rol() == Rol.CLIENTE || claimsOpt.get().rol() == Rol.ADMIN_HOTEL))
                || esAdminHotel(session)) {
            // Sin esto, un huesped o admin de hotel podria aceptar o finalizar viajes enviando el taxistaId de otro en el body
            throw new ForbiddenException("Solo un taxista puede realizar esta accion");
        }
        Optional<Long> conductorId = taxistaIdDeConductor(session);
        if (conductorId.isPresent()) {
            if (bodyTaxistaId != null && !bodyTaxistaId.equals(conductorId.get())) {
                throw new ForbiddenException("El taxistaId enviado no coincide con el taxista autenticado");
            }
            return conductorId.get();
        }
        if (bodyTaxistaId != null) {
            return bodyTaxistaId;
        }
        throw new IllegalArgumentException("Se requiere autenticación con token Bearer o indicar taxistaId en la solicitud");
    }
}
