package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.auth.Usuario;
import com.hotelgo.taxiservice.auth.UsuarioRepository;
import com.hotelgo.taxiservice.common.ConflictException;
import com.hotelgo.taxiservice.common.ValidadorTaxista;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.taxista.dto.CalificacionRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaActualizarRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaRegistroRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import com.hotelgo.taxiservice.viaje.EstadoViaje;
import com.hotelgo.taxiservice.viaje.SentidoViaje;
import com.hotelgo.taxiservice.viaje.Viaje;
import com.hotelgo.taxiservice.viaje.ViajeRepository;
import com.hotelgo.taxiservice.fotos.FotoUrlPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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

    /** Validacion de fotoUrl / fotoAutoUrl (Fase 4). Opcional: sin ella (pruebas unitarias) no se valida. */
    private FotoUrlPolicy fotoUrlPolicy;

    @Autowired(required = false)
    public void setFotoUrlPolicy(FotoUrlPolicy fotoUrlPolicy) {
        this.fotoUrlPolicy = fotoUrlPolicy;
    }

    /** Opcional (pruebas unitarias sin Spring): al deshabilitar cierra la sesion de Firebase del taxista. */
    private com.hotelgo.taxiservice.auth.FirebaseAdminService firebaseAdmin;

    @Autowired(required = false)
    public void setFirebaseAdmin(com.hotelgo.taxiservice.auth.FirebaseAdminService firebaseAdmin) {
        this.firebaseAdmin = firebaseAdmin;
    }

    private String foto(String valor, String campo) {
        return fotoUrlPolicy == null ? valor : fotoUrlPolicy.validar(valor, campo);
    }

    @Transactional
    public TaxistaResponse registrar(TaxistaRegistroRequest request) {
        ValidadorTaxista.validarDatos(request.getTipoDocumento(), request.getNumeroDocumento(),
                request.getFechaNacimiento(), request.getTelefono());
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            ValidadorTaxista.validarPassword(request.getPassword());
        }
        String firebaseUid = request.getFirebaseUid() != null && !request.getFirebaseUid().isBlank()
                ? request.getFirebaseUid().trim()
                : null;

        if (firebaseUid != null) {
            taxistaRepository.findByFirebaseUid(firebaseUid).ifPresent(t -> {
                throw new IllegalArgumentException("Ya existe un taxista registrado con ese UID de Firebase");
            });
        }
        taxistaRepository.findByCorreoElectronicoIgnoreCase(request.getCorreoElectronico().trim()).ifPresent(t -> {
            throw new IllegalArgumentException("Ya existe un taxista registrado con ese correo");
        });
        taxistaRepository.findByNumeroDocumento(request.getNumeroDocumento().trim()).ifPresent(t -> {
            throw new IllegalArgumentException("Ya existe un taxista registrado con ese número de documento");
        });
        taxistaRepository.findByPlacaAuto(request.getPlacaAuto().trim().toUpperCase()).ifPresent(t -> {
            throw new IllegalArgumentException("Ya existe un taxista registrado con esa placa");
        });
        usuarioRepository.findByCorreoIgnoreCase(request.getCorreoElectronico().trim()).ifPresent(u -> {
            throw new IllegalArgumentException("Ya existe una cuenta de usuario con ese correo electrónico");
        });

        Taxista taxista = new Taxista();
        taxista.setFirebaseUid(firebaseUid);
        taxista.setNombres(request.getNombres().trim());
        taxista.setApellidos(request.getApellidos().trim());
        taxista.setTipoDocumento(request.getTipoDocumento());
        taxista.setNumeroDocumento(request.getNumeroDocumento().trim());
        taxista.setFechaNacimiento(request.getFechaNacimiento());
        taxista.setCorreoElectronico(request.getCorreoElectronico().trim());
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            taxista.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        }
        taxista.setTelefono(request.getTelefono().trim());
        taxista.setDomicilio(request.getDomicilio().trim());
        taxista.setFotoUrl(foto(request.getFotoUrl(), "fotoUrl"));
        taxista.setPlacaAuto(request.getPlacaAuto().trim().toUpperCase());
        taxista.setMarcaAuto(limpiarOpcional(request.getMarcaAuto()));
        taxista.setModeloAuto(limpiarOpcional(request.getModeloAuto()));
        taxista.setColorAuto(limpiarOpcional(request.getColorAuto()));
        taxista.setFotoAutoUrl(foto(request.getFotoAutoUrl(), "fotoAutoUrl"));
        if (request.getCapacidadPasajeros() != null) taxista.setCapacidadPasajeros(request.getCapacidadPasajeros());
        if (request.getAceptaNinos() != null) taxista.setAceptaNinos(request.getAceptaNinos());
        if (request.getAceptaMascotas() != null) taxista.setAceptaMascotas(request.getAceptaMascotas());
        if (request.getVehiculoAccesible() != null) taxista.setVehiculoAccesible(request.getVehiculoAccesible());
        taxista.setEstado(EstadoTaxista.PENDIENTE);

        taxista = taxistaRepository.save(taxista);

        String hashParaUsuario = taxista.getPasswordHash() != null
                ? taxista.getPasswordHash()
                : passwordEncoder.encode(UUID.randomUUID().toString());

        Usuario usuario = new Usuario();
        usuario.setNombres(taxista.getNombres());
        usuario.setApellidos(taxista.getApellidos());
        usuario.setCorreo(taxista.getCorreoElectronico());
        usuario.setTelefono(taxista.getTelefono());
        usuario.setPasswordHash(hashParaUsuario);
        usuario.setRol(Rol.TAXISTA);
        usuario.setTaxistaId(taxista.getId());
        usuario.setActivo(true);
        usuarioRepository.save(usuario);

        emailService.enviarSolicitudRecibida(taxista);

        return toResponse(taxista);
    }

    @Transactional
    public TaxistaResponse actualizar(Long id, TaxistaActualizarRequest request) {
        Taxista taxista = buscarOFallar(id);
        ValidadorTaxista.validarDatos(request.getTipoDocumento(), request.getNumeroDocumento(),
                request.getFechaNacimiento(), request.getTelefono());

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
        // Las fotos solo cambian si se envían: la web ya no las edita por URL y no debe borrarlas al guardar
        if (request.getFotoUrl() != null && !request.getFotoUrl().isBlank()) {
            taxista.setFotoUrl(foto(request.getFotoUrl(), "fotoUrl"));
        }
        taxista.setPlacaAuto(request.getPlacaAuto().trim().toUpperCase());
        if (request.getMarcaAuto() != null) {
            taxista.setMarcaAuto(limpiarOpcional(request.getMarcaAuto()));
        }
        if (request.getModeloAuto() != null) {
            taxista.setModeloAuto(limpiarOpcional(request.getModeloAuto()));
        }
        if (request.getColorAuto() != null) {
            taxista.setColorAuto(limpiarOpcional(request.getColorAuto()));
        }
        if (request.getFotoAutoUrl() != null && !request.getFotoAutoUrl().isBlank()) {
            taxista.setFotoAutoUrl(foto(request.getFotoAutoUrl(), "fotoAutoUrl"));
        }
        if (request.getCapacidadPasajeros() != null) taxista.setCapacidadPasajeros(request.getCapacidadPasajeros());
        if (request.getAceptaNinos() != null) taxista.setAceptaNinos(request.getAceptaNinos());
        if (request.getAceptaMascotas() != null) taxista.setAceptaMascotas(request.getAceptaMascotas());
        if (request.getVehiculoAccesible() != null) taxista.setVehiculoAccesible(request.getVehiculoAccesible());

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

    /**
     * Consulta un taxista a partir del UID único generado por Firebase Authentication.
     * Usado por la aplicación móvil tras validar correo y contraseña en Firebase Auth
     * para comprobar si el Superadmin ya lo aprobó (estado == HABILITADO).
     */
    @Transactional(readOnly = true)
    public TaxistaResponse buscarPorFirebaseUid(String firebaseUid) {
        Taxista taxista = taxistaRepository.findByFirebaseUid(firebaseUid != null ? firebaseUid.trim() : "")
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró ningún taxista con Firebase UID: " + firebaseUid));
        return toResponse(taxista);
    }

    /**
     * Consulta un taxista por su correo electrónico (y opcionalmente vincula su firebaseUid si aún no lo tenía).
     */
    @Transactional
    public TaxistaResponse buscarPorCorreo(String correo, String firebaseUidOpcional) {
        Taxista taxista = taxistaRepository.findByCorreoElectronicoIgnoreCase(correo != null ? correo.trim() : "")
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró ningún taxista con correo: " + correo));
        if (firebaseUidOpcional != null && !firebaseUidOpcional.isBlank()
                && (taxista.getFirebaseUid() == null || taxista.getFirebaseUid().isBlank())) {
            taxista.setFirebaseUid(firebaseUidOpcional.trim());
            taxista = taxistaRepository.save(taxista);
        }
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

        // Deshabilitar de verdad: la cuenta de acceso (tabla usuarios) queda inactiva y ya no puede iniciar sesión
        // en el portal ni con correo y contraseña; al habilitarlo de nuevo se reactiva.
        boolean cuentaActiva = nuevoEstado != EstadoTaxista.DESHABILITADO;
        usuarioRepository.findByTaxistaId(id).ifPresent(u -> {
            if (!Boolean.valueOf(cuentaActiva).equals(u.getActivo())) {
                u.setActivo(cuentaActiva);
                usuarioRepository.save(u);
            }
        });

        // La sesion de Firebase de la app sigue viva (se renueva sola) hasta que se revoquen sus refresh tokens
        if (nuevoEstado == EstadoTaxista.DESHABILITADO && firebaseAdmin != null) {
            firebaseAdmin.revocarSesiones(guardado.getFirebaseUid());
        }

        // Notificar por correo con diseño institucional si fue aprobado / habilitado o deshabilitado
        if (nuevoEstado == EstadoTaxista.HABILITADO && estadoAnterior != EstadoTaxista.HABILITADO) {
            emailService.enviarNotificacionAprobacion(guardado);
        } else if (nuevoEstado == EstadoTaxista.DESHABILITADO && estadoAnterior != EstadoTaxista.DESHABILITADO) {
            emailService.enviarNotificacionDeshabilitacion(guardado, estadoAnterior == EstadoTaxista.PENDIENTE);
        }

        return toResponse(guardado);
    }

    @Transactional
    public void calificar(Long taxistaId, CalificacionRequest request) {
        calificar(taxistaId, request, null);
    }

    /**
     * clienteUid != null (huesped de la app): solo puede calificar al taxista de un servicio SUYO ya
     * FINALIZADO, identificado por referenciaServicio, y una sola vez por servicio.
     */
    public void calificar(Long taxistaId, CalificacionRequest request, String clienteUid) {
        Taxista taxista = buscarOFallar(taxistaId);
        if (clienteUid != null) {
            String ref = request.getReferenciaServicio();
            if (ref == null || ref.isBlank()) {
                throw new IllegalArgumentException("Indica la referencia del servicio que quieres calificar");
            }
            boolean ida = ref.endsWith("-IDA");
            String codigo = ida ? ref.substring(0, ref.length() - 4) : ref;
            SentidoViaje sentido = ida ? SentidoViaje.AEROPUERTO_HOTEL : SentidoViaje.HOTEL_AEROPUERTO;
            List<Viaje> hechos = viajeRepository
                    .findByCodigoReservaAndClienteUidAndEstado(codigo, clienteUid, EstadoViaje.FINALIZADO)
                    .stream().filter(v -> v.sentidoEfectivo() == sentido).toList();
            if (hechos.isEmpty()) {
                throw new ForbiddenException("Solo puedes calificar un servicio tuyo ya finalizado");
            }
            if (hechos.stream().noneMatch(v -> v.getConductor() != null && v.getConductor().getId().equals(taxistaId))) {
                throw new ForbiddenException("Ese taxista no realizo el servicio indicado");
            }
            if (calificacionRepository.existsByReferenciaServicio(ref)) {
                throw new ConflictException("Este servicio ya fue calificado");
            }
        }

        Calificacion calificacion = new Calificacion();
        calificacion.setTaxista(taxista);
        calificacion.setPuntuacion(request.getPuntuacion());
        calificacion.setComentario(request.getComentario());
        calificacion.setReferenciaServicio(request.getReferenciaServicio());
        calificacionRepository.save(calificacion);
    }

    private static String limpiarOpcional(String valor) {
        return valor != null && !valor.isBlank() ? valor.trim() : null;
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
