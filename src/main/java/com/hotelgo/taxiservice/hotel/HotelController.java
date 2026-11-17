package com.hotelgo.taxiservice.hotel;

import com.hotelgo.taxiservice.viaje.ViajeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/hoteles")
@RequiredArgsConstructor
public class HotelController {

    private final HotelRepository hotelRepository;
    private final ViajeRepository viajeRepository;

    public record HotelRequest(String nombre, String direccion, String telefono,
                               Integer estrellas, String encargado, String correo) {}

    public record EstadoRequest(EstadoHotel estado) {}

    public record HotelResponse(Long id, String nombre, String direccion, String telefono,
                                Integer estrellas, String encargado, String correo,
                                EstadoHotel estado, long viajes) {}

    @GetMapping
    public List<HotelResponse> listar() {
        return hotelRepository.findAllByOrderByNombreAsc().stream().map(this::toResponse).toList();
    }

    @PostMapping
    public ResponseEntity<?> crear(@RequestBody HotelRequest r) {
        if (blank(r.nombre()) || blank(r.direccion()) || blank(r.telefono())
                || r.estrellas() == null || r.estrellas() < 1 || r.estrellas() > 5) {
            return error(HttpStatus.BAD_REQUEST, "Nombre, dirección, teléfono y categoría (1-5) son obligatorios.");
        }
        if (hotelRepository.existsByNombreIgnoreCase(r.nombre().trim())) {
            return error(HttpStatus.CONFLICT, "Ya existe un hotel con ese nombre.");
        }
        Hotel h = new Hotel();
        h.setNombre(r.nombre().trim());
        h.setDireccion(r.direccion().trim());
        h.setTelefono(r.telefono().trim());
        h.setEstrellas(r.estrellas());
        h.setEncargado(blank(r.encargado()) ? null : r.encargado().trim());
        h.setCorreo(blank(r.correo()) ? null : r.correo().trim());
        h.setEstado(EstadoHotel.ACTIVO);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(hotelRepository.save(h)));
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<?> cambiarEstado(@PathVariable Long id, @RequestBody EstadoRequest r) {
        if (r.estado() == null) {
            return error(HttpStatus.BAD_REQUEST, "Estado inválido.");
        }
        return hotelRepository.findById(id).<ResponseEntity<?>>map(h -> {
            h.setEstado(r.estado());
            return ResponseEntity.ok(toResponse(hotelRepository.save(h)));
        }).orElseGet(() -> error(HttpStatus.NOT_FOUND, "Hotel no encontrado."));
    }

    private HotelResponse toResponse(Hotel h) {
        return new HotelResponse(h.getId(), h.getNombre(), h.getDireccion(), h.getTelefono(),
                h.getEstrellas(), h.getEncargado(), h.getCorreo(), h.getEstado(),
                viajeRepository.countDeHotel(h.getId(), h.getNombre()));
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static ResponseEntity<?> error(HttpStatus status, String msg) {
        return ResponseEntity.status(status).body(Map.of("message", msg));
    }
}