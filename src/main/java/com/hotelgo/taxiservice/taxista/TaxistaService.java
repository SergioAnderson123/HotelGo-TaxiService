package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.auth.Usuario;
import com.hotelgo.taxiservice.auth.UsuarioRepository;
import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.taxista.dto.CalificacionRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaActualizarRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaRegistroRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import com.hotelgo.taxiservice.viaje.EstadoViaje;
import com.hotelgo.taxiservice.viaje.ViajeRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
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
    private final UsuarioRepository usuarioRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final EmailService emailService;

    public TaxistaService(TaxistaRepository taxistaRepository, CalificacionRepository calificacionRepository,
                          ViajeRepository viajeRepository, UsuarioRepository usuarioRepository,
                          BCryptPasswordEncoder passwordEncoder, EmailService emailService) {
        this.taxistaRepository = taxistaRepository;
        this.calificacionRepository = calificacionRepository;
        this.viajeRepository = viajeRepository;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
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
        usuarioRepository.findByCorreoIgnoreCase(request.getCorreoElectronico()).ifPresent(u -> {
            throw new IllegalArgumentException("Ya existe una cuenta de usuario con ese correo electrónico");
        });

        Taxista taxista = new Taxista();
        taxista.setNombres(request.getNombres());
        taxista.setApellidos(request.getApellidos());
        taxista.setTipoDocumento(request.getTipoDocumento());
        taxista.setNumeroDocumento(request.getNumeroDocumento());
        taxista.setFechaNacimiento(request.getFechaNacimiento());
        taxista.setCorreoElectronico(request.getCorreoElectronico());
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            taxista.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        }
        taxista.setTelefono(request.getTelefono());
        taxista.setDomicilio(request.getDomicilio());
        taxista.setFotoUrl(request.getFotoUrl());
        taxista.setPlacaAuto(request.getPlacaAuto());
        taxista.setFotoAutoUrl(request.getFotoAutoUrl());
        taxista.setEstado(EstadoTaxista.PENDIENTE);

        taxista = taxistaRepository.save(taxista);

        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            Usuario usuario = new Usuario();
            usuario.setNombres(taxista.getNombres());
            usuario.setApellidos(taxista.getApellidos());
            usuario.setCorreo(taxista.getCorreoElectronico());
            usuario.setTelefono(taxista.getTelefono());
            usuario.setPasswordHash(taxista.getPasswordHash());
            usuario.setRol(Rol.TAXISTA);
            usuario.setTaxistaId(taxista.getId());
            usuario.setActivo(true);
            usuarioRepository.save(usuario);
        }

        return toResponse(taxista);
    }

    @Transactional
    public TaxistaResponse actualizar(Long id, TaxistaActualizarRequest request) {
        Taxista taxista = buscarOFallar(id);

        // Validar unicidad si cambian correo, documento o placa
        taxistaRepository.findByCorreoElectronico(request.getCorreoElectronico().trim()).ifPresent(t -> {
            if (!t.getId().equals(id)) {
                throw new IllegalArgumentException("Ya existe otro taxista registrado con ese correo electrónico");
            }
        });
        taxistaRepository.findByNumeroDocumento(request.getNumeroDocumento().trim()).ifPresent(t -> {
            if (!t.getId().equals(id)) {
                throw new IllegalArgumentException("Ya existe otro taxista registrado con ese número de documento");
            }
        });
        taxistaRepository.findByPlacaAuto(request.getPlacaAuto().trim().toUpperCase()).ifPresent(t -> {
            if (!t.getId().equals(id)) {
                throw new IllegalArgumentException("Ya existe otro taxista registrado con esa placa");
            }
        });
        usuarioRepository.findByCorreoIgnoreCase(request.getCorreoElectronico().trim()).ifPresent(u -> {
            if (u.getTaxistaId() == null || !u.getTaxistaId().equals(id)) {
                throw new IllegalArgumentException("Ya existe una cuenta de usuario con ese correo electrónico");
            }
        });

        taxista.setNombres(request.getNombres().trim());
        taxista.setApellidos(request.getApellidos().trim());
        taxista.setTipoDocumento(request.getTipoDocumento());
        taxista.setNumeroDocumento(request.getNumeroDocumento().trim());
        taxista.setFechaNacimiento(request.getFechaNacimiento());
        taxista.setCorreoElectronico(request.getCorreoElectronico().trim());
        taxista.setTelefono(request.getTelefono().trim());
        taxista.setDomicilio(request.getDomicilio().trim());
        taxista.setFotoUrl(request.getFotoUrl() != null && !request.getFotoUrl().isBlank() ? request.getFotoUrl().trim() : null);
        taxista.setPlacaAuto(request.getPlacaAuto().trim().toUpperCase());
        taxista.setFotoAutoUrl(request.getFotoAutoUrl() != null && !request.getFotoAutoUrl().isBlank() ? request.getFotoAutoUrl().trim() : null);

        taxista = taxistaRepository.save(taxista);

        final Taxista taxistaActualizado = taxista;
        usuarioRepository.findByTaxistaId(id).ifPresent(u -> {
            u.setNombres(taxistaActualizado.getNombres());
            u.setApellidos(taxistaActualizado.getApellidos());
            u.setCorreo(taxistaActualizado.getCorreoElectronico());
            u.setTelefono(taxistaActualizado.getTelefono());
            usuarioRepository.save(u);
        });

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
        EstadoTaxista estadoAnterior = taxista.getEstado();
        taxista.setEstado(nuevoEstado);
        Taxista guardado = taxistaRepository.save(taxista);

        // Notificar por correo con diseño institucional si fue aprobado / habilitado
        if (nuevoEstado == EstadoTaxista.HABILITADO && estadoAnterior != EstadoTaxista.HABILITADO) {
            emailService.enviarNotificacionAprobacion(guardado);
        }

        return toResponse(guardado);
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
