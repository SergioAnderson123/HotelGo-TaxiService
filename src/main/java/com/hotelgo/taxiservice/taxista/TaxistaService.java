package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import com.hotelgo.taxiservice.taxista.dto.CalificacionRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaActualizarRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaRegistroRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import com.hotelgo.taxiservice.viaje.EstadoViaje;
import com.hotelgo.taxiservice.viaje.ViajeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class TaxistaService {

    private final TaxistaRepository taxistaRepository;
    private final CalificacionRepository calificacionRepository;
    private final ViajeRepository viajeRepository;

    public TaxistaService(TaxistaRepository taxistaRepository, CalificacionRepository calificacionRepository,
                          ViajeRepository viajeRepository) {
        this.taxistaRepository = taxistaRepository;
        this.calificacionRepository = calificacionRepository;
        this.viajeRepository = viajeRepository;
    }

    @Transactional
    public TaxistaResponse registrar(TaxistaRegistroRequest request) {
        taxistaRepository.findByCorreoElectronico(request.getCorreoElectronico()).ifPresent(t -> {
            throw new IllegalArgumentException("Ya existe un taxista registrado con ese correo");
        });
        taxistaRepository.findByNumeroDocumento(request.getNumeroDocumento()).ifPresent(t -> {
            throw new IllegalArgumentException("Ya existe un taxista registrado con ese número de documento");
        });
        taxistaRepository.findByPlacaAuto(request.getPlacaAuto()).ifPresent(t -> {
            throw new IllegalArgumentException("Ya existe un taxista registrado con esa placa");
        });

        Taxista taxista = new Taxista();
        taxista.setNombres(request.getNombres());
        taxista.setApellidos(request.getApellidos());
        taxista.setTipoDocumento(request.getTipoDocumento());
        taxista.setNumeroDocumento(request.getNumeroDocumento());
        taxista.setFechaNacimiento(request.getFechaNacimiento());
        taxista.setCorreoElectronico(request.getCorreoElectronico());
        taxista.setTelefono(request.getTelefono());
        taxista.setDomicilio(request.getDomicilio());
        taxista.setFotoUrl(request.getFotoUrl());
        taxista.setPlacaAuto(request.getPlacaAuto());
        taxista.setFotoAutoUrl(request.getFotoAutoUrl());
        taxista.setEstado(EstadoTaxista.PENDIENTE);

        taxista = taxistaRepository.save(taxista);
        return toResponse(taxista);
    }

    @Transactional
    public TaxistaResponse actualizar(Long id, TaxistaActualizarRequest request) {
        Taxista taxista = buscarOFallar(id);

        // Validar unicidad si cambian correo, documento o placa
        taxistaRepository.findByCorreoElectronico(request.getCorreoElectronico()).ifPresent(t -> {
            if (!t.getId().equals(id)) {
                throw new IllegalArgumentException("Ya existe otro taxista registrado con ese correo electrónico");
            }
        });
        taxistaRepository.findByNumeroDocumento(request.getNumeroDocumento()).ifPresent(t -> {
            if (!t.getId().equals(id)) {
                throw new IllegalArgumentException("Ya existe otro taxista registrado con ese número de documento");
            }
        });
        taxistaRepository.findByPlacaAuto(request.getPlacaAuto()).ifPresent(t -> {
            if (!t.getId().equals(id)) {
                throw new IllegalArgumentException("Ya existe otro taxista registrado con esa placa");
            }
        });

        taxista.setNombres(request.getNombres());
        taxista.setApellidos(request.getApellidos());
        taxista.setTipoDocumento(request.getTipoDocumento());
        taxista.setNumeroDocumento(request.getNumeroDocumento());
        taxista.setFechaNacimiento(request.getFechaNacimiento());
        taxista.setCorreoElectronico(request.getCorreoElectronico());
        taxista.setTelefono(request.getTelefono());
        taxista.setDomicilio(request.getDomicilio());
        if (request.getFotoUrl() != null && !request.getFotoUrl().isBlank()) {
            taxista.setFotoUrl(request.getFotoUrl());
        }
        taxista.setPlacaAuto(request.getPlacaAuto());
        if (request.getFotoAutoUrl() != null && !request.getFotoAutoUrl().isBlank()) {
            taxista.setFotoAutoUrl(request.getFotoAutoUrl());
        }

        taxista = taxistaRepository.save(taxista);
        return toResponse(taxista);
    }

    @Transactional(readOnly = true)
    public TaxistaResponse obtener(Long id) {
        return toResponse(buscarOFallar(id));
    }

    @Transactional(readOnly = true)
    public TaxistaResponse buscarPorDocumento(String numeroDocumento) {
        Taxista taxista = taxistaRepository.findByNumeroDocumento(numeroDocumento)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró ningún taxista con documento: " + numeroDocumento));
        return toResponse(taxista);
    }

    @Transactional(readOnly = true)
    public List<TaxistaResponse> listarTodos() {
        return taxistaRepository.findAll()
                .stream().map(this::toResponse).toList();
    }

    /** Habilitados y sin un servicio de taxi en curso. */
    @Transactional(readOnly = true)
    public List<TaxistaResponse> listarDisponibles() {
        Set<Long> ocupados = new HashSet<>(viajeRepository.findConductoresConEstado(EstadoViaje.ACTIVOS));
        return taxistaRepository.findByEstado(EstadoTaxista.HABILITADO)
                .stream().filter(t -> !ocupados.contains(t.getId()))
                .map(this::toResponse).toList();
    }

    @Transactional
    public TaxistaResponse cambiarEstado(Long id, EstadoTaxista nuevoEstado) {
        // PENDIENTE solo existe al autoregistrarse: el Superadmin aprueba (HABILITADO) o rechaza/deshabilita
        if (nuevoEstado == EstadoTaxista.PENDIENTE) {
            throw new IllegalArgumentException("Un taxista no puede volver al estado PENDIENTE");
        }
        Taxista taxista = buscarOFallar(id);
        taxista.setEstado(nuevoEstado);
        return toResponse(taxistaRepository.save(taxista));
    }

    @Transactional
    public void calificar(Long taxistaId, CalificacionRequest request) {
        Taxista taxista = buscarOFallar(taxistaId);

        Calificacion calificacion = new Calificacion();
        calificacion.setTaxista(taxista);
        calificacion.setPuntuacion(request.getPuntuacion());
        calificacion.setComentario(request.getComentario());
        calificacion.setReferenciaServicio(request.getReferenciaServicio());
        calificacionRepository.save(calificacion);
    }

    private Taxista buscarOFallar(Long id) {
        return taxistaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Taxista no encontrado: " + id));
    }

    public TaxistaResponse toResponse(Taxista taxista) {
        Double promedio = calificacionRepository.promedioPorTaxista(taxista.getId());
        return new TaxistaResponse(taxista, promedio);
    }
}
