package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.common.ConflictException;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import com.hotelgo.taxiservice.hotel.Hotel;
import com.hotelgo.taxiservice.hotel.HotelRepository;
import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import com.hotelgo.taxiservice.viaje.dto.AccionTaxistaRequest;
import com.hotelgo.taxiservice.viaje.dto.SolicitarViajeRequest;
import com.hotelgo.taxiservice.viaje.dto.ViajeResponse;
import com.hotelgo.taxiservice.push.NotificadorViajes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Flujo del servicio de taxi: SOLICITADO → ASIGNADO → EN_CAMINO → EN_TRASLADO → FINALIZADO.
 */
@Service
public class ViajeService {

    private static final String QR_CARACTERES = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ViajeRepository viajeRepository;
    private final TaxistaRepository taxistaRepository;
    private final TaxistaService taxistaService;
    private HotelRepository hotelRepository;

    /**
     * Publica los cambios de estado para las notificaciones push. Es opcional (setter) para que el servicio siga
     * pudiendo construirse sin Spring en las pruebas unitarias.
     */
    private ApplicationEventPublisher publisher;

    @Autowired(required = false)
    public void setPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Autowired(required = false)
    public void setHotelRepository(HotelRepository hotelRepository) {
        this.hotelRepository = hotelRepository;
    }

    private void publicar(Long viajeId, NotificadorViajes.Tipo tipo) {
        if (publisher != null && viajeId != null) {
            publisher.publishEvent(new NotificadorViajes.ViajeEvento(viajeId, tipo));
        }
    }

    public ViajeService(ViajeRepository viajeRepository, TaxistaRepository taxistaRepository,
                        TaxistaService taxistaService) {
        this.viajeRepository = viajeRepository;
        this.taxistaRepository = taxistaRepository;
        this.taxistaService = taxistaService;
    }

    /** La app móvil pide el taxi; la respuesta incluye el código QR para el hotel. */
    @Transactional
    public ViajeResponse solicitar(SolicitarViajeRequest request) {
        return solicitar(request, null);
    }

    /** clienteUid es el UID de Firebase del huesped (null cuando lo pide el panel web). */
    @Transactional
    public ViajeResponse solicitar(SolicitarViajeRequest request, String clienteUid) {
        SentidoViaje sentido = request.getSentido() != null ? request.getSentido() : SentidoViaje.HOTEL_AEROPUERTO;
        // Una reserva puede tener a la vez su ida y su vuelta, pero no dos del mismo sentido
        if (viajeRepository.findByCodigoReservaAndEstadoIn(request.getCodigoReserva(), EstadoViaje.ABIERTOS)
                .stream().anyMatch(v -> v.sentidoEfectivo() == sentido)) {
            throw new ConflictException("La reserva " + request.getCodigoReserva() + " ya tiene un servicio de taxi en curso");
        }
        Viaje viaje = new Viaje();
        viaje.setCodigoReserva(request.getCodigoReserva());
        viaje.setPasajero(request.getPasajero());
        viaje.setHotelId(resolverHotelId(request.getHotelId(), request.getHotelNombre()));
        viaje.setHotelNombre(request.getHotelNombre());
        viaje.setHotelDireccion(request.getHotelDireccion());
        viaje.setOrigenLatitud(request.getOrigenLatitud());
        viaje.setOrigenLongitud(request.getOrigenLongitud());
        viaje.setAeropuerto(request.getAeropuerto());
        viaje.setDestinoLatitud(request.getDestinoLatitud());
        viaje.setDestinoLongitud(request.getDestinoLongitud());
        viaje.setNotas(request.getNotas());
        viaje.setSentido(sentido);
        viaje.setCantidadPasajeros(request.getCantidadPasajeros());
        viaje.setCantidadNinos(request.getCantidadNinos());
        viaje.setCantidadMascotas(request.getCantidadMascotas());
        viaje.setRequiereAccesible(request.getRequiereAccesible());
        viaje.setFechaHoraProgramada(request.getFechaHoraProgramada());
        // La foto la carga la app del taxista: solo se acepta una URL https (nada de esquemas raros)
        String foto = request.getPasajeroFotoUrl();
        viaje.setPasajeroFotoUrl(foto != null && foto.startsWith("https://") ? foto : null);
        viaje.setEstado(EstadoViaje.SOLICITADO);
        viaje.setFechaSolicitud(LocalDateTime.now());
        viaje.setCodigoQr(generarCodigoQr());
        viaje.setClienteUid(clienteUid);
        Viaje guardado = viajeRepository.save(viaje);
        publicar(guardado.getId(), NotificadorViajes.Tipo.SOLICITADO);
        return toResponse(guardado, true);
    }

    @Transactional(readOnly = true)
    public List<ViajeResponse> listar(EstadoViaje estado, Long taxistaId) {
        List<Viaje> viajes;
        if (taxistaId != null) {
            viajes = viajeRepository.findByConductorIdOrderByFechaSolicitudDesc(taxistaId);
            if (estado != null) viajes = viajes.stream().filter(v -> v.getEstado() == estado).toList();
        } else if (estado != null) {
            viajes = viajeRepository.findByEstadoOrderByFechaSolicitudAsc(estado);
        } else {
            viajes = viajeRepository.findAllByOrderByFechaSolicitudDesc();
        }
        return viajes.stream().map(v -> toResponse(v, false)).toList();
    }

    /** Servicios de un huesped (los mas recientes primero), con filtro opcional por estado. */
    @Transactional(readOnly = true)
    public List<ViajeResponse> listarDeCliente(String clienteUid, EstadoViaje estado) {
        List<Viaje> viajes = viajeRepository.findByClienteUidOrderByFechaSolicitudDesc(clienteUid);
        if (estado != null) viajes = viajes.stream().filter(v -> v.getEstado() == estado).toList();
        return viajes.stream().map(v -> toResponse(v, false)).toList();
    }

    /** Falla con 404 (no revela que existe) si el servicio no pertenece a ese huesped. */
    @Transactional(readOnly = true)
    public void verificarDueno(Long id, String clienteUid) {
        Viaje viaje = buscarOFallar(id);
        if (clienteUid == null || !clienteUid.equals(viaje.getClienteUid())) {
            throw new ResourceNotFoundException("Servicio de taxi no encontrado: " + id);
        }
    }

    /**
     * Un taxista solo puede listar los pedidos SOLICITADOS disponibles (si esta HABILITADO)
     * o sus propios servicios (historial y servicio en curso). Consultar los de otro taxista responde 403.
     */
    @Transactional(readOnly = true)
    public List<ViajeResponse> listarParaTaxista(Long miTaxistaId, EstadoViaje estado, Long filtroTaxistaId) {
        if (filtroTaxistaId != null && !filtroTaxistaId.equals(miTaxistaId)) {
            throw new ForbiddenException("Un taxista solo puede consultar sus propios servicios");
        }
        if (filtroTaxistaId == null && estado == EstadoViaje.SOLICITADO) {
            Taxista taxista = verificarTaxistaHabilitado(miTaxistaId);
            // Solo los pedidos que su vehículo puede cubrir
            return viajeRepository.findByEstadoOrderByFechaSolicitudAsc(EstadoViaje.SOLICITADO).stream()
                    .filter(v -> Compatibilidad.motivoDeRechazo(taxista, v) == null)
                    .map(v -> toResponse(v, false))
                    .toList();
        }
        return listar(estado, miTaxistaId);
    }

    /** Un taxista solo puede ver un servicio si es el suyo, o si sigue SOLICITADO y el taxista esta HABILITADO. */
    @Transactional(readOnly = true)
    public void verificarAccesoTaxista(Long id, Long taxistaId) {
        Viaje viaje = buscarOFallar(id);
        if (viaje.getConductor() != null && viaje.getConductor().getId().equals(taxistaId)) {
            return;
        }
        if (viaje.getEstado() == EstadoViaje.SOLICITADO) {
            verificarTaxistaHabilitado(taxistaId);
            return;
        }
        throw new ForbiddenException("Este servicio no está asignado al taxista " + taxistaId);
    }

    /**
     * Un administrador de hotel ({@code ADMIN_HOTEL}) solo puede listar los servicios de su propio hotel.
     * Si envía un {@code filtroHotelId} de otro hotel, responde 403.
     */
    @Transactional(readOnly = true)
    public List<ViajeResponse> listarParaHotel(Long miHotelId, EstadoViaje estado, Long filtroHotelId) {
        if (miHotelId == null) {
            throw new ForbiddenException("El administrador de hotel no tiene un hotel asignado");
        }
        if (filtroHotelId != null && !filtroHotelId.equals(miHotelId)) {
            throw new ForbiddenException("Un administrador de hotel solo puede consultar los servicios de su propio hotel");
        }
        return listarPorHotel(miHotelId, estado);
    }

    /** Lista los servicios de un hotel aliado por su {@code hotelId} (y respaldo por nombre), con filtro opcional de estado. */
    @Transactional(readOnly = true)
    public List<ViajeResponse> listarPorHotel(Long hotelId, EstadoViaje estado) {
        String nombreHotel = nombreDeHotel(hotelId);
        List<Viaje> viajes = nombreHotel != null
                ? viajeRepository.findDeHotelOrderByFechaSolicitudDesc(hotelId, nombreHotel)
                : viajeRepository.findByHotelIdOrderByFechaSolicitudDesc(hotelId);
        if (estado != null) {
            viajes = viajes.stream().filter(v -> v.getEstado() == estado).toList();
        }
        return viajes.stream().map(v -> toResponse(v, false)).toList();
    }

    /** Un administrador de hotel solo puede acceder o cancelar servicios de su propio hotel. */
    @Transactional(readOnly = true)
    public void verificarAccesoHotel(Long id, Long miHotelId) {
        if (miHotelId == null) {
            throw new ForbiddenException("El administrador de hotel no tiene un hotel asignado");
        }
        Viaje viaje = buscarOFallar(id);
        if (miHotelId.equals(viaje.getHotelId())) {
            return;
        }
        if (viaje.getHotelId() == null && viaje.getHotelNombre() != null) {
            String nombreHotel = nombreDeHotel(miHotelId);
            if (nombreHotel != null && nombreHotel.equalsIgnoreCase(viaje.getHotelNombre().trim())) {
                return;
            }
        }
        throw new ForbiddenException("Este servicio no pertenece al hotel " + miHotelId);
    }

    private Long resolverHotelId(Long requestHotelId, String hotelNombre) {
        if (requestHotelId != null) {
            return requestHotelId;
        }
        if (hotelRepository != null && hotelNombre != null && !hotelNombre.isBlank()) {
            return hotelRepository.findByNombreIgnoreCase(hotelNombre.trim())
                    .map(Hotel::getId)
                    .orElse(null);
        }
        return null;
    }

    private String nombreDeHotel(Long hotelId) {
        if (hotelRepository == null || hotelId == null) {
            return null;
        }
        return hotelRepository.findById(hotelId).map(Hotel::getNombre).orElse(null);
    }

    @Transactional(readOnly = true)
    public ViajeResponse obtener(Long id) {
        return toResponse(buscarOFallar(id), false);
    }

    /** El taxista acepta un pedido: queda ASIGNADO y deja de estar disponible para los demás. */
    @Transactional
    public ViajeResponse aceptar(Long id, AccionTaxistaRequest.Aceptar request) {
        Viaje pedido = buscarOFallar(id);
        Taxista taxista = verificarTaxistaHabilitado(request.getTaxistaId());
        String motivo = Compatibilidad.motivoDeRechazo(taxista, pedido);
        if (motivo != null) {
            throw new ConflictException(motivo);
        }
        if (viajeRepository.existsByConductorIdAndEstadoIn(taxista.getId(), EstadoViaje.ACTIVOS)) {
            throw new ConflictException("El taxista ya tiene un servicio en curso");
        }
        int actualizados = viajeRepository.asignarSiSigueSolicitado(id, taxista, LocalDateTime.now(),
                EstadoViaje.ASIGNADO, EstadoViaje.SOLICITADO);
        if (actualizados == 0) {
            throw new ConflictException("El pedido ya no está disponible (otro taxista lo aceptó o fue cancelado)");
        }
        publicar(id, NotificadorViajes.Tipo.ASIGNADO);
        return toResponse(buscarOFallar(id), false);
    }

    /** El taxista avanza el estado: ASIGNADO → EN_CAMINO → EN_TRASLADO. */
    @Transactional
    public ViajeResponse cambiarEstado(Long id, AccionTaxistaRequest.CambiarEstado request) {
        Viaje viaje = buscarDelTaxista(id, request.getTaxistaId());
        EstadoViaje esperado = viaje.getEstado().siguienteManual();
        if (request.getEstado() == EstadoViaje.FINALIZADO) {
            throw new ConflictException("El servicio se finaliza validando el código QR del cliente");
        }
        if (esperado == null || request.getEstado() != esperado) {
            throw new ConflictException("No se puede pasar de " + viaje.getEstado() + " a " + request.getEstado());
        }
        viaje.setEstado(esperado);
        Viaje guardado = viajeRepository.save(viaje);
        publicar(guardado.getId(), esperado == EstadoViaje.EN_CAMINO
                ? NotificadorViajes.Tipo.EN_CAMINO : NotificadorViajes.Tipo.EN_TRASLADO);
        return toResponse(guardado, false);
    }

    /** El dispositivo del taxista reporta su ubicación periódicamente durante el servicio. */
    @Transactional
    public ViajeResponse actualizarUbicacion(Long id, AccionTaxistaRequest.Ubicacion request) {
        Viaje viaje = buscarDelTaxista(id, request.getTaxistaId());
        if (!EstadoViaje.ACTIVOS.contains(viaje.getEstado())) {
            throw new ConflictException("Solo se registra la ubicación mientras el servicio está activo");
        }
        viaje.setUbicacionLatitud(request.getLatitud());
        viaje.setUbicacionLongitud(request.getLongitud());
        viaje.setUbicacionActualizada(LocalDateTime.now());
        return toResponse(viajeRepository.save(viaje), false);
    }

    /** El taxista escanea el QR del cliente al llegar al aeropuerto. */
    @Transactional
    public ViajeResponse finalizar(Long id, AccionTaxistaRequest.Finalizar request) {
        Viaje viaje = buscarDelTaxista(id, request.getTaxistaId());
        if (viaje.getEstado() != EstadoViaje.EN_TRASLADO) {
            throw new ConflictException("Solo se puede finalizar un servicio EN_TRASLADO (estado actual: " + viaje.getEstado() + ")");
        }
        if (!viaje.getCodigoQr().equalsIgnoreCase(request.getCodigoQr().trim())) {
            throw new ConflictException("El código QR no corresponde a este servicio");
        }
        viaje.setEstado(EstadoViaje.FINALIZADO);
        viaje.setFechaFinalizacion(LocalDateTime.now());
        Viaje guardado = viajeRepository.save(viaje);
        publicar(guardado.getId(), NotificadorViajes.Tipo.FINALIZADO);
        return toResponse(guardado, false);
    }

    /** Cancelación: solo antes de que el taxista salga a recoger al cliente. */
    @Transactional
    public ViajeResponse cancelar(Long id) {
        Viaje viaje = buscarOFallar(id);
        if (viaje.getEstado() != EstadoViaje.SOLICITADO && viaje.getEstado() != EstadoViaje.ASIGNADO) {
            throw new ConflictException("No se puede cancelar un servicio en estado " + viaje.getEstado());
        }
        viaje.setEstado(EstadoViaje.CANCELADO);
        viaje.setFechaFinalizacion(LocalDateTime.now());
        Viaje guardado = viajeRepository.save(viaje);
        publicar(guardado.getId(), NotificadorViajes.Tipo.CANCELADO);
        return toResponse(guardado, false);
    }

    /**
     * Tarea programada: los servicios que llevan SOLICITADOS desde antes de {@code limite} sin que ningun taxista los
     * acepte pasan a CANCELADO y el huesped recibe un aviso. Cada uno se cancela de forma atomica: si un taxista lo
     * acepta justo en ese instante, gana el taxista.
     *
     * @return cuantos se expiraron
     */
    @Transactional
    public int expirarSolicitados(LocalDateTime limite) {
        int expirados = 0;
        for (Long id : viajeRepository.idsSolicitadosAnterioresA(limite, EstadoViaje.SOLICITADO)) {
            if (viajeRepository.cancelarSiSigueSolicitado(id, LocalDateTime.now(),
                    EstadoViaje.CANCELADO, EstadoViaje.SOLICITADO) == 1) {
                publicar(id, NotificadorViajes.Tipo.EXPIRADO);
                expirados++;
            }
        }
        return expirados;
    }

    private Viaje buscarOFallar(Long id) {
        return viajeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Servicio de taxi no encontrado: " + id));
    }

    private Taxista verificarTaxistaHabilitado(Long taxistaId) {
        Taxista taxista = taxistaRepository.findById(taxistaId)
                .orElseThrow(() -> new ResourceNotFoundException("Taxista no encontrado: " + taxistaId));
        if (taxista.getEstado() != EstadoTaxista.HABILITADO) {
            throw new ForbiddenException("El taxista no está habilitado para prestar servicios");
        }
        return taxista;
    }

    private Viaje buscarDelTaxista(Long id, Long taxistaId) {
        Viaje viaje = buscarOFallar(id);
        if (viaje.getConductor() == null || !viaje.getConductor().getId().equals(taxistaId)) {
            throw new ForbiddenException("Este servicio no está asignado al taxista " + taxistaId);
        }
        if (viaje.getConductor().getEstado() != EstadoTaxista.HABILITADO) {
            throw new ForbiddenException("El taxista no está habilitado para prestar servicios");
        }
        return viaje;
    }

    private String generarCodigoQr() {
        String codigo;
        do {
            StringBuilder sb = new StringBuilder("TX-");
            for (int i = 0; i < 8; i++) {
                sb.append(QR_CARACTERES.charAt(RANDOM.nextInt(QR_CARACTERES.length())));
            }
            codigo = sb.toString();
        } while (viajeRepository.existsByCodigoQr(codigo));
        return codigo;
    }

    private ViajeResponse toResponse(Viaje viaje, boolean incluirQr) {
        ViajeResponse dto = new ViajeResponse();
        dto.setId(viaje.getId());
        dto.setCodigoReserva(viaje.getCodigoReserva());
        dto.setPasajero(viaje.getPasajero());
        dto.setHotelId(viaje.getHotelId());
        dto.setHotelNombre(viaje.getHotelNombre());
        dto.setHotelDireccion(viaje.getHotelDireccion());
        dto.setOrigenLatitud(viaje.getOrigenLatitud());
        dto.setOrigenLongitud(viaje.getOrigenLongitud());
        dto.setAeropuerto(viaje.getAeropuerto());
        dto.setDestinoLatitud(viaje.getDestinoLatitud());
        dto.setDestinoLongitud(viaje.getDestinoLongitud());
        dto.setNotas(viaje.getNotas());
        dto.setSentido(viaje.sentidoEfectivo());
        dto.setCantidadPasajeros(viaje.getCantidadPasajeros());
        dto.setCantidadNinos(viaje.getCantidadNinos());
        dto.setCantidadMascotas(viaje.getCantidadMascotas());
        dto.setRequiereAccesible(viaje.getRequiereAccesible());
        dto.setFechaHoraProgramada(viaje.getFechaHoraProgramada());
        dto.setPasajeroFotoUrl(viaje.getPasajeroFotoUrl());
        dto.setEstado(viaje.getEstado());
        dto.setFechaSolicitud(viaje.getFechaSolicitud());
        dto.setFechaAsignacion(viaje.getFechaAsignacion());
        dto.setFechaFinalizacion(viaje.getFechaFinalizacion());
        if (viaje.getConductor() != null) {
            dto.setConductor(taxistaService.toResponse(viaje.getConductor()));
        }
        if (viaje.getUbicacionLatitud() != null) {
            dto.setUbicacion(new ViajeResponse.Ubicacion(viaje.getUbicacionLatitud(),
                    viaje.getUbicacionLongitud(), viaje.getUbicacionActualizada()));
        }
        if (incluirQr) dto.setCodigoQr(viaje.getCodigoQr());
        return dto;
    }
}
