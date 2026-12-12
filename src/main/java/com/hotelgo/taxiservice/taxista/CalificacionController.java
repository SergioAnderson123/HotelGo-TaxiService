package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.auth.JwtAuthenticationFilter;
import com.hotelgo.taxiservice.auth.JwtService;
import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Historial de calificaciones (puntaje y comentario) que recibió un taxista.
 * Lo ve el propio taxista en su app o el Superadmin; un huésped no.
 */
@RestController
@RequestMapping("/api/taxistas")
public class CalificacionController {

    /** Calificación tal como se muestra en el historial del taxista. */
    public record CalificacionResponse(Long id, Integer puntuacion, String comentario,
                                       LocalDateTime fecha, String referenciaServicio) {
        static CalificacionResponse desde(Calificacion c) {
            return new CalificacionResponse(c.getId(), c.getPuntuacion(), c.getComentario(),
                    c.getFecha(), c.getReferenciaServicio());
        }
    }

    private final TaxistaRepository taxistaRepository;
    private final CalificacionRepository calificacionRepository;

    public CalificacionController(TaxistaRepository taxistaRepository,
                                  CalificacionRepository calificacionRepository) {
        this.taxistaRepository = taxistaRepository;
        this.calificacionRepository = calificacionRepository;
    }

    /** Calificaciones del taxista, la más reciente primero. */
    @GetMapping("/{id}/calificaciones")
    public List<CalificacionResponse> listar(@PathVariable Long id) {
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
        if (!taxistaRepository.existsById(id)) {
            throw new ResourceNotFoundException("Taxista no encontrado: " + id);
        }
        return calificacionRepository.findByTaxistaIdOrderByFechaDesc(id).stream()
                .map(CalificacionResponse::desde)
                .toList();
    }
}
