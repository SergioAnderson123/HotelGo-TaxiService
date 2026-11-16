package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.taxista.dto.CalificacionRequest;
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

/**
 * API REST para la gestión de taxistas, consumida por la aplicación web
 * y por la aplicación móvil principal.
 */
@RestController
@RequestMapping("/api/taxistas")
public class TaxistaController {

    private final TaxistaService taxistaService;

    public TaxistaController(TaxistaService taxistaService) {
        this.taxistaService = taxistaService;
    }

    /** Autoregistro del taxista desde la aplicación web. Queda en estado PENDIENTE. */
    @PostMapping
    public ResponseEntity<TaxistaResponse> registrar(@Valid @RequestBody TaxistaRegistroRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(taxistaService.registrar(request));
    }

    /** Obtiene los datos del taxista actualmente autenticado en la sesión. */
    @GetMapping("/mi-perfil")
    public ResponseEntity<TaxistaResponse> miPerfil(HttpSession session) {
        Object taxistaId = session.getAttribute(com.hotelgo.taxiservice.auth.AuthController.SESSION_TAXISTA);
        if (taxistaId instanceof Long id) {
            return ResponseEntity.ok(taxistaService.obtener(id));
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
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

    /** Actualización de información personal y del vehículo del taxista. */
    @PutMapping("/{id}")
    public TaxistaResponse actualizar(@PathVariable Long id, @Valid @RequestBody TaxistaActualizarRequest request) {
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
        return taxistaService.cambiarEstado(id, request.getEstado());
    }

    /** La app móvil registra la calificación que el cliente dejó al taxista. */
    @PostMapping("/{id}/calificaciones")
    public ResponseEntity<Void> calificar(@PathVariable Long id, @Valid @RequestBody CalificacionRequest request) {
        taxistaService.calificar(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
