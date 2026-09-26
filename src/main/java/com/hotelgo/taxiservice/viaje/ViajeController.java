package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.viaje.dto.AccionTaxistaRequest;
import com.hotelgo.taxiservice.viaje.dto.SolicitarViajeRequest;
import com.hotelgo.taxiservice.viaje.dto.ViajeResponse;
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

/**
 * API REST del servicio de taxi consumida por la app móvil (hotel/cliente y taxista)
 * y por el panel web. Ver API.md para el contrato completo.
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
        return ResponseEntity.status(HttpStatus.CREATED).body(viajeService.solicitar(request));
    }

    /**
     * Listado general. {@code ?estado=SOLICITADO} da los pedidos que los taxistas pueden
     * aceptar; {@code ?taxistaId=} da los servicios de un taxista.
     */
    @GetMapping
    public List<ViajeResponse> listar(@RequestParam(required = false) EstadoViaje estado,
                                      @RequestParam(required = false) Long taxistaId) {
        return viajeService.listar(estado, taxistaId);
    }

    /** Estado del servicio, datos del taxista asignado y su última ubicación. */
    @GetMapping("/{id}")
    public ViajeResponse obtener(@PathVariable Long id) {
        return viajeService.obtener(id);
    }

    @PostMapping("/{id}/aceptar")
    public ViajeResponse aceptar(@PathVariable Long id, @Valid @RequestBody AccionTaxistaRequest.Aceptar request) {
        return viajeService.aceptar(id, request);
    }

    @PatchMapping("/{id}/estado")
    public ViajeResponse cambiarEstado(@PathVariable Long id,
                                       @Valid @RequestBody AccionTaxistaRequest.CambiarEstado request) {
        return viajeService.cambiarEstado(id, request);
    }

    @PutMapping("/{id}/ubicacion")
    public ViajeResponse actualizarUbicacion(@PathVariable Long id,
                                             @Valid @RequestBody AccionTaxistaRequest.Ubicacion request) {
        return viajeService.actualizarUbicacion(id, request);
    }

    @PostMapping("/{id}/finalizar")
    public ViajeResponse finalizar(@PathVariable Long id, @Valid @RequestBody AccionTaxistaRequest.Finalizar request) {
        return viajeService.finalizar(id, request);
    }

    @PostMapping("/{id}/cancelar")
    public ViajeResponse cancelar(@PathVariable Long id) {
        return viajeService.cancelar(id);
    }
}
