package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.taxista.dto.CalificacionRequest;
import com.hotelgo.taxiservice.taxista.dto.CambiarEstadoRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaRegistroRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * API REST consumida por la app móvil principal (ver restricción del plan de
 * proyecto: la app móvil NUNCA accede a esta base de datos directamente,
 * solo a través de estos endpoints).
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

    @GetMapping("/{id}")
    public TaxistaResponse obtener(@PathVariable Long id) {
        return taxistaService.obtener(id);
    }

    /** Listado de TODOS los taxistas para el panel de administración. */
    @GetMapping
    public List<TaxistaResponse> listarTodos() {
        return taxistaService.listarTodos();
    }

    /** Usado por la app móvil para listar taxistas habilitados y disponibles. */
    @GetMapping("/disponibles")
    public List<TaxistaResponse> listarDisponibles() {
        return taxistaService.listarDisponibles();
    }

    /** El Superadmin habilita o deshabilita a un taxista. */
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
