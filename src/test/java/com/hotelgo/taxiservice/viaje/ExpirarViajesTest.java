package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.push.NotificadorViajes;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Los servicios que nadie acepta expiran, sin pisar a un taxista que acepta justo en ese instante. */
@ExtendWith(MockitoExtension.class)
class ExpirarViajesTest {

    @Mock
    private ViajeRepository viajeRepository;
    @Mock
    private TaxistaRepository taxistaRepository;
    @Mock
    private TaxistaService taxistaService;
    @Mock
    private ApplicationEventPublisher publisher;

    private ViajeService service;

    @BeforeEach
    void setUp() {
        service = new ViajeService(viajeRepository, taxistaRepository, taxistaService);
        service.setPublisher(publisher);
    }

    @Test
    void cancelaCadaServicioViejoYAvisaAlHuesped() {
        LocalDateTime limite = LocalDateTime.now().minusMinutes(30);
        when(viajeRepository.idsSolicitadosAnterioresA(limite, EstadoViaje.SOLICITADO)).thenReturn(List.of(5L, 6L));
        when(viajeRepository.cancelarSiSigueSolicitado(any(), any(), eq(EstadoViaje.CANCELADO), eq(EstadoViaje.SOLICITADO)))
                .thenReturn(1);

        assertEquals(2, service.expirarSolicitados(limite));

        ArgumentCaptor<Object> c = ArgumentCaptor.forClass(Object.class);
        verify(publisher, times(2)).publishEvent(c.capture());
        assertEquals(new NotificadorViajes.ViajeEvento(5L, NotificadorViajes.Tipo.EXPIRADO), c.getAllValues().get(0));
        assertEquals(new NotificadorViajes.ViajeEvento(6L, NotificadorViajes.Tipo.EXPIRADO), c.getAllValues().get(1));
    }

    @Test
    void siUnTaxistaLoAceptoJustoAhoraNoSeCancelaNiSeAvisa() {
        LocalDateTime limite = LocalDateTime.now().minusMinutes(30);
        when(viajeRepository.idsSolicitadosAnterioresA(limite, EstadoViaje.SOLICITADO)).thenReturn(List.of(5L, 6L));
        when(viajeRepository.cancelarSiSigueSolicitado(eq(5L), any(), any(), any())).thenReturn(0); // ya lo acepto alguien
        when(viajeRepository.cancelarSiSigueSolicitado(eq(6L), any(), any(), any())).thenReturn(1);

        assertEquals(1, service.expirarSolicitados(limite));

        verify(publisher, times(1)).publishEvent(new NotificadorViajes.ViajeEvento(6L, NotificadorViajes.Tipo.EXPIRADO));
        verify(publisher, never()).publishEvent(new NotificadorViajes.ViajeEvento(5L, NotificadorViajes.Tipo.EXPIRADO));
    }

    @Test
    void sinServiciosViejosNoHaceNada() {
        when(viajeRepository.idsSolicitadosAnterioresA(any(), any())).thenReturn(List.of());

        assertEquals(0, service.expirarSolicitados(LocalDateTime.now()));

        verify(viajeRepository, never()).cancelarSiSigueSolicitado(any(), any(), any(), any());
        verifyNoInteractions(publisher);
    }
}
