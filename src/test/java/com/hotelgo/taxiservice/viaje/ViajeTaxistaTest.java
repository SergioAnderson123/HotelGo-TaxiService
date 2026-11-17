package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.auth.UsuarioRepository;
import com.hotelgo.taxiservice.common.ConflictException;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.taxista.CalificacionRepository;
import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import com.hotelgo.taxiservice.viaje.dto.AccionTaxistaRequest;
import com.hotelgo.taxiservice.viaje.dto.ViajeResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Fase 2 (flujo del taxista):
 * - Un taxista no habilitado (PENDIENTE o DESHABILITADO) recibe 403 en las operaciones de conductor.
 * - Un taxista solo ve sus propios viajes y (si esta HABILITADO) los SOLICITADOS disponibles.
 * - Flujo completo: aceptar (atomico) -> EN_CAMINO -> EN_TRASLADO + ubicacion -> finalizar con QR.
 */
@ExtendWith(MockitoExtension.class)
class ViajeTaxistaTest {

    @Mock
    private ViajeRepository viajeRepository;
    @Mock
    private TaxistaRepository taxistaRepository;
    @Mock
    private CalificacionRepository calificacionRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private BCryptPasswordEncoder passwordEncoder;
    @Mock
    private EmailService emailService;

    private TaxistaService taxistaService;
    private ViajeService viajeService;

    @BeforeEach
    void setUp() {
        taxistaService = new TaxistaService(taxistaRepository, calificacionRepository, viajeRepository,
                usuarioRepository, passwordEncoder, emailService);
        viajeService = new ViajeService(viajeRepository, taxistaRepository, taxistaService);
    }

    private static Taxista taxista(long id, EstadoTaxista estado) {
        Taxista t = new Taxista();
        t.setId(id);
        t.setNombres("Carlos");
        t.setApellidos("Quispe");
        t.setPlacaAuto("V2C-452");
        t.setMarcaAuto("Toyota");
        t.setModeloAuto("Corolla");
        t.setColorAuto("Blanco");
        t.setEstado(estado);
        return t;
    }

    private static Viaje viaje(long id, EstadoViaje estado, Taxista conductor, String qr) {
        Viaje v = new Viaje();
        v.setId(id);
        v.setCodigoReserva("HG-100");
        v.setPasajero("Pasajero");
        v.setHotelNombre("Kuntur Wasi");
        v.setHotelDireccion("Calle 1");
        v.setOrigenLatitud(-13.51);
        v.setOrigenLongitud(-71.97);
        v.setAeropuerto("CUZ");
        v.setEstado(estado);
        v.setConductor(conductor);
        v.setCodigoQr(qr);
        return v;
    }

    // ---- Listado y visibilidad para el taxista ----

    @Test
    void listarParaTaxista_SolicitadosExigeEstarHabilitado() {
        when(taxistaRepository.findById(3L)).thenReturn(Optional.of(taxista(3L, EstadoTaxista.PENDIENTE)));
        assertThrows(ForbiddenException.class,
                () -> viajeService.listarParaTaxista(3L, EstadoViaje.SOLICITADO, null));
        verify(viajeRepository, never()).findByEstadoOrderByFechaSolicitudAsc(any());
    }

    @Test
    void listarParaTaxista_HabilitadoVeLosSolicitados() {
        when(taxistaRepository.findById(1L)).thenReturn(Optional.of(taxista(1L, EstadoTaxista.HABILITADO)));
        when(viajeRepository.findByEstadoOrderByFechaSolicitudAsc(EstadoViaje.SOLICITADO))
                .thenReturn(List.of(viaje(10L, EstadoViaje.SOLICITADO, null, "TX-ABCD1234")));

        List<ViajeResponse> res = viajeService.listarParaTaxista(1L, EstadoViaje.SOLICITADO, null);
        assertEquals(1, res.size());
        assertNull(res.get(0).getCodigoQr(), "El QR nunca se expone en el listado al taxista");
    }

    @Test
    void listarParaTaxista_SinFiltroDevuelveSoloLosSuyosYRechazaLosDeOtro() {
        Taxista yo = taxista(1L, EstadoTaxista.HABILITADO);
        when(viajeRepository.findByConductorIdOrderByFechaSolicitudDesc(1L))
                .thenReturn(List.of(viaje(20L, EstadoViaje.FINALIZADO, yo, "TX-11112222")));

        assertEquals(1, viajeService.listarParaTaxista(1L, null, null).size());
        assertEquals(1, viajeService.listarParaTaxista(1L, EstadoViaje.FINALIZADO, 1L).size());
        assertThrows(ForbiddenException.class, () -> viajeService.listarParaTaxista(1L, null, 2L));
        verify(viajeRepository, never()).findAllByOrderByFechaSolicitudDesc();
    }

    @Test
    void verificarAccesoTaxista_SoloPermiteElSuyoOSolicitadoSiHabilitado() {
        Taxista yo = taxista(1L, EstadoTaxista.HABILITADO);
        Taxista otro = taxista(2L, EstadoTaxista.HABILITADO);
        Taxista pendiente = taxista(3L, EstadoTaxista.PENDIENTE);

        when(viajeRepository.findById(10L)).thenReturn(Optional.of(viaje(10L, EstadoViaje.EN_CAMINO, yo, "TX-1")));
        assertDoesNotThrow(() -> viajeService.verificarAccesoTaxista(10L, 1L));

        when(viajeRepository.findById(11L)).thenReturn(Optional.of(viaje(11L, EstadoViaje.EN_CAMINO, otro, "TX-2")));
        assertThrows(ForbiddenException.class, () -> viajeService.verificarAccesoTaxista(11L, 1L));

        when(viajeRepository.findById(12L)).thenReturn(Optional.of(viaje(12L, EstadoViaje.SOLICITADO, null, "TX-3")));
        when(taxistaRepository.findById(1L)).thenReturn(Optional.of(yo));
        assertDoesNotThrow(() -> viajeService.verificarAccesoTaxista(12L, 1L));

        when(taxistaRepository.findById(3L)).thenReturn(Optional.of(pendiente));
        assertThrows(ForbiddenException.class, () -> viajeService.verificarAccesoTaxista(12L, 3L));
    }

    // ---- Flujo operativo: aceptar -> estado -> ubicacion -> finalizar ----

    @Test
    void aceptar_RechazaTaxistaPendienteOcupadoOPedidoYaTomado() {
        Viaje solicitado = viaje(10L, EstadoViaje.SOLICITADO, null, "TX-QR");
        when(viajeRepository.findById(10L)).thenReturn(Optional.of(solicitado));

        AccionTaxistaRequest.Aceptar req = new AccionTaxistaRequest.Aceptar();
        req.setTaxistaId(1L);

        // 1) Taxista PENDIENTE -> 403
        when(taxistaRepository.findById(1L)).thenReturn(Optional.of(taxista(1L, EstadoTaxista.PENDIENTE)));
        assertThrows(ForbiddenException.class, () -> viajeService.aceptar(10L, req));

        // 2) Taxista HABILITADO pero ya con servicio en curso -> 409
        Taxista habilitado = taxista(1L, EstadoTaxista.HABILITADO);
        when(taxistaRepository.findById(1L)).thenReturn(Optional.of(habilitado));
        when(viajeRepository.existsByConductorIdAndEstadoIn(1L, EstadoViaje.ACTIVOS)).thenReturn(true);
        assertThrows(ConflictException.class, () -> viajeService.aceptar(10L, req));

        // 3) Otro taxista lo tomo justo antes (UPDATE devuelve 0) -> 409
        when(viajeRepository.existsByConductorIdAndEstadoIn(1L, EstadoViaje.ACTIVOS)).thenReturn(false);
        when(viajeRepository.asignarSiSigueSolicitado(eq(10L), eq(habilitado), any(),
                eq(EstadoViaje.ASIGNADO), eq(EstadoViaje.SOLICITADO))).thenReturn(0);
        assertThrows(ConflictException.class, () -> viajeService.aceptar(10L, req));
    }

    @Test
    void flujoCompletoDelConductor_AceptarAvanzarUbicacionYFinalizarConQr() {
        Taxista chofer = taxista(1L, EstadoTaxista.HABILITADO);
        Viaje v = viaje(10L, EstadoViaje.ASIGNADO, chofer, "TX-ABCD1234");
        when(viajeRepository.findById(10L)).thenReturn(Optional.of(v));
        when(viajeRepository.save(any(Viaje.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1) ASIGNADO -> EN_CAMINO
        AccionTaxistaRequest.CambiarEstado aEnCamino = new AccionTaxistaRequest.CambiarEstado();
        aEnCamino.setTaxistaId(1L);
        aEnCamino.setEstado(EstadoViaje.EN_CAMINO);
        ViajeResponse r1 = viajeService.cambiarEstado(10L, aEnCamino);
        assertEquals(EstadoViaje.EN_CAMINO, r1.getEstado());
        assertEquals("Toyota", r1.getConductor().getMarcaAuto());
        assertEquals("Corolla", r1.getConductor().getModeloAuto());
        assertEquals("Blanco", r1.getConductor().getColorAuto());

        // 2) Reportar ubicacion en vivo
        AccionTaxistaRequest.Ubicacion ubic = new AccionTaxistaRequest.Ubicacion();
        ubic.setTaxistaId(1L);
        ubic.setLatitud(-13.5210);
        ubic.setLongitud(-71.9650);
        ViajeResponse rUbic = viajeService.actualizarUbicacion(10L, ubic);
        assertNotNull(rUbic.getUbicacion());
        assertEquals(-13.5210, rUbic.getUbicacion().getLatitud());

        // 3) EN_CAMINO -> EN_TRASLADO (intentar saltar a FINALIZADO sin QR falla con 409)
        AccionTaxistaRequest.CambiarEstado aFinalizadoSinQr = new AccionTaxistaRequest.CambiarEstado();
        aFinalizadoSinQr.setTaxistaId(1L);
        aFinalizadoSinQr.setEstado(EstadoViaje.FINALIZADO);
        assertThrows(ConflictException.class, () -> viajeService.cambiarEstado(10L, aFinalizadoSinQr));

        AccionTaxistaRequest.CambiarEstado aEnTraslado = new AccionTaxistaRequest.CambiarEstado();
        aEnTraslado.setTaxistaId(1L);
        aEnTraslado.setEstado(EstadoViaje.EN_TRASLADO);
        assertEquals(EstadoViaje.EN_TRASLADO, viajeService.cambiarEstado(10L, aEnTraslado).getEstado());

        // 4) Finalizar con QR incorrecto -> 409; con QR correcto -> FINALIZADO
        AccionTaxistaRequest.Finalizar finMal = new AccionTaxistaRequest.Finalizar();
        finMal.setTaxistaId(1L);
        finMal.setCodigoQr("TX-OTRO0000");
        assertThrows(ConflictException.class, () -> viajeService.finalizar(10L, finMal));

        AccionTaxistaRequest.Finalizar finOk = new AccionTaxistaRequest.Finalizar();
        finOk.setTaxistaId(1L);
        finOk.setCodigoQr(" tx-abcd1234 ");
        ViajeResponse rFin = viajeService.finalizar(10L, finOk);
        assertEquals(EstadoViaje.FINALIZADO, rFin.getEstado());
        assertNotNull(rFin.getFechaFinalizacion());
    }

    @Test
    void taxistaDeshabilitadoEnCursoRecibe403() {
        Taxista suspendido = taxista(1L, EstadoTaxista.DESHABILITADO);
        Viaje v = viaje(10L, EstadoViaje.ASIGNADO, suspendido, "TX-ABCD1234");
        when(viajeRepository.findById(10L)).thenReturn(Optional.of(v));

        AccionTaxistaRequest.CambiarEstado req = new AccionTaxistaRequest.CambiarEstado();
        req.setTaxistaId(1L);
        req.setEstado(EstadoViaje.EN_CAMINO);
        assertThrows(ForbiddenException.class, () -> viajeService.cambiarEstado(10L, req));
    }
}
