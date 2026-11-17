package com.hotelgo.taxiservice.push;

import com.hotelgo.taxiservice.push.NotificadorViajes.Tipo;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.viaje.EstadoViaje;
import com.hotelgo.taxiservice.viaje.Viaje;
import com.hotelgo.taxiservice.viaje.ViajeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Cada cambio del servicio avisa a quien corresponde, y solo a esos dispositivos. */
@ExtendWith(MockitoExtension.class)
class NotificadorViajesTest {

    @Mock
    private ViajeRepository viajeRepository;
    @Mock
    private DispositivoRepository dispositivoRepository;
    @Mock
    private PushSender pushSender;

    private NotificadorViajes notificador;

    @BeforeEach
    void setUp() {
        notificador = new NotificadorViajes(viajeRepository, dispositivoRepository, pushSender);
    }

    private static Taxista taxista() {
        Taxista t = new Taxista();
        t.setId(3L);
        t.setNombres("Carlos");
        t.setApellidos("Quispe");
        t.setPlacaAuto("V2C-452");
        t.setFirebaseUid("uid-taxista");
        return t;
    }

    private static Viaje viaje(EstadoViaje estado, Taxista conductor, String clienteUid) {
        Viaje v = new Viaje();
        v.setId(12L);
        v.setCodigoReserva("TX-2026-0001");
        v.setPasajero("Harold");
        v.setHotelNombre("Kuntur Wasi Boutique");
        v.setAeropuerto("Aeropuerto de Cusco");
        v.setEstado(estado);
        v.setConductor(conductor);
        v.setClienteUid(clienteUid);
        return v;
    }

    private PushMensaje enviado() {
        ArgumentCaptor<PushMensaje> c = ArgumentCaptor.forClass(PushMensaje.class);
        verify(pushSender).enviar(c.capture());
        return c.getValue();
    }

    @Test
    void pedidoNuevoAvisaATaxistasHabilitados() {
        when(dispositivoRepository.tokensDeTaxistasHabilitados()).thenReturn(List.of("t1", "t2"));

        notificador.notificar(viaje(EstadoViaje.SOLICITADO, null, "uid-huesped"), Tipo.SOLICITADO);

        PushMensaje m = enviado();
        assertEquals(List.of("t1", "t2"), m.tokens());
        assertEquals("NUEVO_VIAJE", m.datos().get("type"));
        assertEquals("12", m.datos().get("viajeId"));
        assertTrue(m.cuerpo().contains("Kuntur Wasi Boutique"));
    }

    @Test
    void asignacionAvisaAlHuespedConLosDatosDelTaxista() {
        when(dispositivoRepository.tokensDeUsuario("uid-huesped")).thenReturn(List.of("h1"));

        notificador.notificar(viaje(EstadoViaje.ASIGNADO, taxista(), "uid-huesped"), Tipo.ASIGNADO);

        PushMensaje m = enviado();
        assertEquals(List.of("h1"), m.tokens());
        assertEquals("TAXI_ASIGNADO", m.datos().get("type"));
        assertTrue(m.cuerpo().contains("Carlos Quispe"));
        assertTrue(m.cuerpo().contains("V2C-452"));
    }

    @Test
    void enCaminoEnTrasladoYFinalizadoAvisanAlHuesped() {
        when(dispositivoRepository.tokensDeUsuario("uid-huesped")).thenReturn(List.of("h1"));

        notificador.notificar(viaje(EstadoViaje.EN_CAMINO, taxista(), "uid-huesped"), Tipo.EN_CAMINO);
        notificador.notificar(viaje(EstadoViaje.EN_TRASLADO, taxista(), "uid-huesped"), Tipo.EN_TRASLADO);
        notificador.notificar(viaje(EstadoViaje.FINALIZADO, taxista(), "uid-huesped"), Tipo.FINALIZADO);

        ArgumentCaptor<PushMensaje> c = ArgumentCaptor.forClass(PushMensaje.class);
        verify(pushSender, times(3)).enviar(c.capture());
        assertEquals(List.of("TAXI_EN_CAMINO", "TAXI_EN_TRASLADO", "TAXI_FINALIZADO"),
                c.getAllValues().stream().map(m -> m.datos().get("type")).toList());
    }

    @Test
    void cancelacionAvisaAlTaxistaAsignado() {
        when(dispositivoRepository.tokensDeUsuario("uid-taxista")).thenReturn(List.of("tx1"));

        notificador.notificar(viaje(EstadoViaje.CANCELADO, taxista(), "uid-huesped"), Tipo.CANCELADO);

        PushMensaje m = enviado();
        assertEquals(List.of("tx1"), m.tokens());
        assertEquals("TAXI_CANCELADO", m.datos().get("type"));
    }

    @Test
    void servicioExpiradoAvisaAlHuesped() {
        when(dispositivoRepository.tokensDeUsuario("uid-huesped")).thenReturn(List.of("h1"));

        notificador.notificar(viaje(EstadoViaje.CANCELADO, null, "uid-huesped"), Tipo.EXPIRADO);

        PushMensaje m = enviado();
        assertEquals(List.of("h1"), m.tokens());
        assertEquals("TAXI_EXPIRADO", m.datos().get("type"));
        assertTrue(m.cuerpo().contains("volver a solicitarlo"));
    }

    @Test
    void sinDestinatariosNoSeEnvia() {
        // cancelado antes de que lo acepte un taxista, y viaje pedido desde el panel web (sin uid de huesped)
        notificador.notificar(viaje(EstadoViaje.CANCELADO, null, "uid-huesped"), Tipo.CANCELADO);
        notificador.notificar(viaje(EstadoViaje.ASIGNADO, taxista(), null), Tipo.ASIGNADO);
        when(dispositivoRepository.tokensDeTaxistasHabilitados()).thenReturn(List.of());
        notificador.notificar(viaje(EstadoViaje.SOLICITADO, null, null), Tipo.SOLICITADO);

        verify(pushSender, never()).enviar(any());
    }

    @Test
    void unFalloAlBuscarElViajeNoPropagaLaExcepcion() {
        when(viajeRepository.findById(12L)).thenThrow(new IllegalStateException("bd caida"));

        assertDoesNotThrow(() -> notificador.alCambiar(new NotificadorViajes.ViajeEvento(12L, Tipo.SOLICITADO)));
        verify(pushSender, never()).enviar(any());
    }

    @Test
    void elEventoCargaElViajeYNotifica() {
        when(viajeRepository.findById(12L)).thenReturn(Optional.of(viaje(EstadoViaje.SOLICITADO, null, "uid-huesped")));
        when(dispositivoRepository.tokensDeTaxistasHabilitados()).thenReturn(List.of("t1"));

        notificador.alCambiar(new NotificadorViajes.ViajeEvento(12L, Tipo.SOLICITADO));

        verify(pushSender).enviar(any());
    }
}
