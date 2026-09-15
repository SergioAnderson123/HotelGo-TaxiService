package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.viaje.dto.ViajeResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/viajes")
@RequiredArgsConstructor
public class ViajeController {

    private final ViajeRepository viajeRepository;

    @GetMapping
    public ResponseEntity<List<ViajeResponse>> getAllViajes() {
        List<ViajeResponse> response = viajeRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
        return ResponseEntity.ok(response);
    }

    private ViajeResponse mapToResponse(Viaje viaje) {
        ViajeResponse dto = new ViajeResponse();
        dto.setId(viaje.getId());
        dto.setFecha(viaje.getFecha());
        dto.setConductorNombres(viaje.getConductor().getNombres());
        dto.setConductorApellidos(viaje.getConductor().getApellidos());
        dto.setPasajero(viaje.getPasajero());
        dto.setOrigen(viaje.getOrigen());
        dto.setDestino(viaje.getDestino());
        dto.setDistanciaKm(viaje.getDistanciaKm());
        dto.setDuracionMinutos(viaje.getDuracionMinutos());
        dto.setTarifa(viaje.getTarifa());
        dto.setEstado(viaje.getEstado());
        return dto;
    }
}
