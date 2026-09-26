package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import com.hotelgo.taxiservice.taxista.dto.CalificacionRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaRegistroRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TaxistaService {

    private final TaxistaRepository taxistaRepository;
    private final CalificacionRepository calificacionRepository;

    public TaxistaService(TaxistaRepository taxistaRepository, CalificacionRepository calificacionRepository) {
        this.taxistaRepository = taxistaRepository;
        this.calificacionRepository = calificacionRepository;
    }

    @Transactional
    public TaxistaResponse registrar(TaxistaRegistroRequest request) {
        taxistaRepository.findByCorreoElectronico(request.getCorreoElectronico()).ifPresent(t -> {
            throw new IllegalArgumentException("Ya existe un taxista registrado con ese correo");
        });
        taxistaRepository.findByNumeroDocumento(request.getNumeroDocumento()).ifPresent(t -> {
            throw new IllegalArgumentException("Ya existe un taxista registrado con ese número de documento");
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

    @Transactional(readOnly = true)
    public TaxistaResponse obtener(Long id) {
        return toResponse(buscarOFallar(id));
    }

    @Transactional(readOnly = true)
    public List<TaxistaResponse> listarTodos() {
        return taxistaRepository.findAll()
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<TaxistaResponse> listarDisponibles() {
        return taxistaRepository.findByEstado(EstadoTaxista.HABILITADO)
                .stream().map(this::toResponse).toList();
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

    private TaxistaResponse toResponse(Taxista taxista) {
        Double promedio = calificacionRepository.promedioPorTaxista(taxista.getId());
        return new TaxistaResponse(taxista, promedio);
    }
}
