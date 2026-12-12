package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.common.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CalificacionControllerTest {

    @Mock
    private TaxistaRepository taxistaRepository;
    @Mock
    private CalificacionRepository calificacionRepository;
    @InjectMocks
    private CalificacionController controller;

    @Test
    void listar_DevuelveLasCalificacionesDelTaxistaEnElOrdenDelRepositorio() {
        Calificacion nueva = new Calificacion();
        nueva.setPuntuacion(5);
        nueva.setComentario("Muy puntual");
        nueva.setReferenciaServicio("HG-1");
        Calificacion vieja = new Calificacion();
        vieja.setPuntuacion(4);
        vieja.setComentario("Bien");
        when(taxistaRepository.existsById(1L)).thenReturn(true);
        when(calificacionRepository.findByTaxistaIdOrderByFechaDesc(1L)).thenReturn(List.of(nueva, vieja));

        var lista = controller.listar(1L);

        assertEquals(2, lista.size());
        assertEquals("Muy puntual", lista.get(0).comentario());
        assertEquals(5, lista.get(0).puntuacion());
        assertEquals("HG-1", lista.get(0).referenciaServicio());
        assertEquals(4, lista.get(1).puntuacion());
    }

    @Test
    void listar_TaxistaInexistente_Falla() {
        when(taxistaRepository.existsById(99L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> controller.listar(99L));
    }
}
