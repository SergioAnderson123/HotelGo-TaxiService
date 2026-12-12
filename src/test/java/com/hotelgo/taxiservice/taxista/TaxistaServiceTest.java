package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.auth.UsuarioRepository;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import com.hotelgo.taxiservice.viaje.ViajeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TaxistaServiceTest {

    @Mock
    private TaxistaRepository taxistaRepository;

    @Mock
    private CalificacionRepository calificacionRepository;

    @Mock
    private ViajeRepository viajeRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private BCryptPasswordEncoder passwordEncoder;

    @Mock
    private EmailService emailService;

    private TaxistaService taxistaService;

    @BeforeEach
    void setUp() {
        taxistaService = new TaxistaService(
                taxistaRepository,
                calificacionRepository,
                viajeRepository,
                usuarioRepository,
                passwordEncoder,
                emailService
        );
    }

    @Test
    void cambiarEstado_DebeEnviarCorreoCuandoPasaDePendienteAHabilitado() {
        Taxista taxista = new Taxista();
        taxista.setId(1L);
        taxista.setNombres("Mario");
        taxista.setApellidos("Vargas");
        taxista.setCorreoElectronico("mario.vargas@test.com");
        taxista.setEstado(EstadoTaxista.PENDIENTE);

        when(taxistaRepository.findById(1L)).thenReturn(Optional.of(taxista));
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TaxistaResponse response = taxistaService.cambiarEstado(1L, EstadoTaxista.HABILITADO);

        assertEquals(EstadoTaxista.HABILITADO, response.getEstado());
        verify(emailService, times(1)).enviarNotificacionAprobacion(any(Taxista.class));
    }

    @Test
    void cambiarEstado_NoDebeEnviarCorreoCuandoSeDeshabilita() {
        Taxista taxista = new Taxista();
        taxista.setId(2L);
        taxista.setNombres("Luis");
        taxista.setApellidos("Castro");
        taxista.setCorreoElectronico("luis.castro@test.com");
        taxista.setEstado(EstadoTaxista.HABILITADO);

        when(taxistaRepository.findById(2L)).thenReturn(Optional.of(taxista));
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TaxistaResponse response = taxistaService.cambiarEstado(2L, EstadoTaxista.DESHABILITADO);

        assertEquals(EstadoTaxista.DESHABILITADO, response.getEstado());
        assertFalse(response.isHabilitado());
        verify(emailService, never()).enviarNotificacionAprobacion(any(Taxista.class));
    }

    @Test
    void buscarPorFirebaseUid_DebeRetornarTaxistaConEstadoYHabilitado() {
        Taxista taxista = new Taxista();
        taxista.setId(5L);
        taxista.setFirebaseUid("uid_firebase_12345");
        taxista.setNombres("Carlos");
        taxista.setApellidos("Quispe");
        taxista.setCorreoElectronico("carlos@test.com");
        taxista.setEstado(EstadoTaxista.HABILITADO);

        when(taxistaRepository.findByFirebaseUid("uid_firebase_12345")).thenReturn(Optional.of(taxista));

        TaxistaResponse response = taxistaService.buscarPorFirebaseUid("uid_firebase_12345");

        assertEquals("uid_firebase_12345", response.getFirebaseUid());
        assertEquals(EstadoTaxista.HABILITADO, response.getEstado());
        assertTrue(response.isHabilitado());
    }

    @Test
    void listarCalificaciones_DebeDevolverLasDelTaxistaMasRecientesPrimero() {
        Taxista taxista = new Taxista();
        taxista.setId(1L);
        Calificacion nueva = new Calificacion();
        nueva.setTaxista(taxista);
        nueva.setPuntuacion(5);
        nueva.setComentario("Muy puntual");
        nueva.setReferenciaServicio("HG-1");
        Calificacion vieja = new Calificacion();
        vieja.setTaxista(taxista);
        vieja.setPuntuacion(4);
        vieja.setComentario("Bien");

        when(taxistaRepository.findById(1L)).thenReturn(Optional.of(taxista));
        when(calificacionRepository.findByTaxistaIdOrderByFechaDesc(1L)).thenReturn(java.util.List.of(nueva, vieja));

        var lista = taxistaService.listarCalificaciones(1L);

        assertEquals(2, lista.size());
        assertEquals("Muy puntual", lista.get(0).comentario());
        assertEquals(5, lista.get(0).puntuacion());
        assertEquals("HG-1", lista.get(0).referenciaServicio());
        assertEquals(4, lista.get(1).puntuacion());
    }

    @Test
    void listarCalificaciones_TaxistaInexistente_DebeFallar() {
        when(taxistaRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(com.hotelgo.taxiservice.common.ResourceNotFoundException.class,
                () -> taxistaService.listarCalificaciones(99L));
    }
}
