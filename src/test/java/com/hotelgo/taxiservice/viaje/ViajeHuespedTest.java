package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.auth.UsuarioRepository;
import com.hotelgo.taxiservice.common.ConflictException;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.taxista.CalificacionRepository;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import com.hotelgo.taxiservice.taxista.dto.CalificacionRequest;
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
import static org.mockito.Mockito.*;

/** Un huesped solo accede a SUS servicios y solo califica un servicio suyo ya terminado, una vez. */
@ExtendWith(MockitoExtension.class)
class ViajeHuespedTest {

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

    private static Taxista taxista(long id) {
        Taxista t = new Taxista();
        t.setId(id);
        return t;
    }

    private static Viaje viaje(String clienteUid, Taxista conductor) {
        Viaje v = new Viaje();
        v.setId(10L);
        v.setClienteUid(clienteUid);
        v.setConductor(conductor);
        v.setEstado(EstadoViaje.FINALIZADO);
        return v;
    }

    private static CalificacionRequest calificacion(String referencia) {
        CalificacionRequest r = new CalificacionRequest();
        r.setPuntuacion(5);
        r.setReferenciaServicio(referencia);
        return r;
    }

    // ---- propiedad del servicio ----

    @Test
    void verificarDueno_AceptaAlDueno() {
        when(viajeRepository.findById(10L)).thenReturn(Optional.of(viaje("uid-A", null)));
        assertDoesNotThrow(() -> viajeService.verificarDueno(10L, "uid-A"));
    }

    @Test
    void verificarDueno_OcultaElServicioDeOtroHuesped() {
        when(viajeRepository.findById(10L)).thenReturn(Optional.of(viaje("uid-A", null)));
        assertThrows(ResourceNotFoundException.class, () -> viajeService.verificarDueno(10L, "uid-B"));
    }

    @Test
    void verificarDueno_RechazaServiciosSinDueno() {
        when(viajeRepository.findById(10L)).thenReturn(Optional.of(viaje(null, null)));
        assertThrows(ResourceNotFoundException.class, () -> viajeService.verificarDueno(10L, "uid-A"));
    }

    @Test
    void listarDeCliente_SoloDevuelveLosSuyosYFiltraPorEstado() {
        Viaje finalizado = viaje("uid-A", null);
        Viaje solicitado = viaje("uid-A", null);
        solicitado.setEstado(EstadoViaje.SOLICITADO);
        when(viajeRepository.findByClienteUidOrderByFechaSolicitudDesc("uid-A")).thenReturn(List.of(finalizado, solicitado));

        assertEquals(2, viajeService.listarDeCliente("uid-A", null).size());
        assertEquals(1, viajeService.listarDeCliente("uid-A", EstadoViaje.SOLICITADO).size());
        verify(viajeRepository, never()).findAllByOrderByFechaSolicitudDesc();
    }

    // ---- calificacion ----

    @Test
    void calificar_AceptaServicioPropioFinalizado() {
        Taxista t = taxista(7);
        when(taxistaRepository.findById(7L)).thenReturn(Optional.of(t));
        when(viajeRepository.findFirstByCodigoReservaAndClienteUidAndEstado("TX-1", "uid-A", EstadoViaje.FINALIZADO))
                .thenReturn(Optional.of(viaje("uid-A", t)));
        when(calificacionRepository.existsByReferenciaServicio("TX-1")).thenReturn(false);

        assertDoesNotThrow(() -> taxistaService.calificar(7L, calificacion("TX-1"), "uid-A"));
        verify(calificacionRepository).save(any());
    }

    @Test
    void calificar_RechazaServicioAjenoOSinFinalizar() {
        when(taxistaRepository.findById(7L)).thenReturn(Optional.of(taxista(7)));
        when(viajeRepository.findFirstByCodigoReservaAndClienteUidAndEstado("TX-1", "uid-B", EstadoViaje.FINALIZADO))
                .thenReturn(Optional.empty());

        assertThrows(ForbiddenException.class, () -> taxistaService.calificar(7L, calificacion("TX-1"), "uid-B"));
        verify(calificacionRepository, never()).save(any());
    }

    @Test
    void calificar_RechazaCalificarAOtroTaxista() {
        when(taxistaRepository.findById(8L)).thenReturn(Optional.of(taxista(8)));
        when(viajeRepository.findFirstByCodigoReservaAndClienteUidAndEstado("TX-1", "uid-A", EstadoViaje.FINALIZADO))
                .thenReturn(Optional.of(viaje("uid-A", taxista(7))));

        assertThrows(ForbiddenException.class, () -> taxistaService.calificar(8L, calificacion("TX-1"), "uid-A"));
    }

    @Test
    void calificar_RechazaDuplicadosYReferenciasVacias() {
        Taxista t = taxista(7);
        when(taxistaRepository.findById(7L)).thenReturn(Optional.of(t));
        when(viajeRepository.findFirstByCodigoReservaAndClienteUidAndEstado("TX-1", "uid-A", EstadoViaje.FINALIZADO))
                .thenReturn(Optional.of(viaje("uid-A", t)));
        when(calificacionRepository.existsByReferenciaServicio("TX-1")).thenReturn(true);

        assertThrows(ConflictException.class, () -> taxistaService.calificar(7L, calificacion("TX-1"), "uid-A"));
        assertThrows(IllegalArgumentException.class, () -> taxistaService.calificar(7L, calificacion(" "), "uid-A"));
    }

    @Test
    void calificar_ElPanelWebSigueSinRestriccion() {
        when(taxistaRepository.findById(7L)).thenReturn(Optional.of(taxista(7)));
        assertDoesNotThrow(() -> taxistaService.calificar(7L, calificacion(null)));
        verify(viajeRepository, never()).findFirstByCodigoReservaAndClienteUidAndEstado(any(), any(), any());
    }
}
