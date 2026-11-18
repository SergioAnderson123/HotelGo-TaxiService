package com.hotelgo.taxiservice.taxista;

import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.auth.Usuario;
import com.hotelgo.taxiservice.auth.UsuarioRepository;
import com.hotelgo.taxiservice.taxista.dto.TaxistaActualizarRequest;
import com.hotelgo.taxiservice.taxista.dto.TaxistaRegistroRequest;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import com.hotelgo.taxiservice.viaje.ViajeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDate;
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

    // ───────── Deshabilitar de verdad ─────────

    private Taxista taxista(long id, EstadoTaxista estado) {
        Taxista t = new Taxista();
        t.setId(id);
        t.setNombres("Rosa");
        t.setApellidos("Huaman");
        t.setCorreoElectronico("rosa@test.com");
        t.setEstado(estado);
        return t;
    }

    private Usuario cuentaDe(long taxistaId, boolean activo) {
        Usuario u = new Usuario();
        u.setRol(Rol.TAXISTA);
        u.setTaxistaId(taxistaId);
        u.setActivo(activo);
        return u;
    }

    @Test
    void cambiarEstado_DeshabilitarDesactivaLaCuentaDeAccesoYAvisaPorCorreo() {
        Taxista t = taxista(3L, EstadoTaxista.HABILITADO);
        Usuario cuenta = cuentaDe(3L, true);
        when(taxistaRepository.findById(3L)).thenReturn(Optional.of(t));
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(i -> i.getArgument(0));
        when(usuarioRepository.findByTaxistaId(3L)).thenReturn(Optional.of(cuenta));

        taxistaService.cambiarEstado(3L, EstadoTaxista.DESHABILITADO);

        assertFalse(cuenta.getActivo(), "Un taxista deshabilitado no debe poder iniciar sesión");
        verify(usuarioRepository).save(cuenta);
        verify(emailService).enviarNotificacionDeshabilitacion(any(Taxista.class), eq(false));
    }

    @Test
    void cambiarEstado_RechazarUnaSolicitudPendienteLoMarcaComoRechazada() {
        Taxista t = taxista(4L, EstadoTaxista.PENDIENTE);
        when(taxistaRepository.findById(4L)).thenReturn(Optional.of(t));
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(i -> i.getArgument(0));

        taxistaService.cambiarEstado(4L, EstadoTaxista.DESHABILITADO);

        verify(emailService).enviarNotificacionDeshabilitacion(any(Taxista.class), eq(true));
    }

    @Test
    void cambiarEstado_HabilitarDeNuevoReactivaLaCuenta() {
        Taxista t = taxista(5L, EstadoTaxista.DESHABILITADO);
        Usuario cuenta = cuentaDe(5L, false);
        when(taxistaRepository.findById(5L)).thenReturn(Optional.of(t));
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(i -> i.getArgument(0));
        when(usuarioRepository.findByTaxistaId(5L)).thenReturn(Optional.of(cuenta));

        taxistaService.cambiarEstado(5L, EstadoTaxista.HABILITADO);

        assertTrue(cuenta.getActivo());
        verify(emailService).enviarNotificacionAprobacion(any(Taxista.class));
    }

    @Test
    void cambiarEstado_AprobarUnPendienteNoTocaLaCuentaYaActiva() {
        Taxista t = taxista(6L, EstadoTaxista.PENDIENTE);
        Usuario cuenta = cuentaDe(6L, true);
        when(taxistaRepository.findById(6L)).thenReturn(Optional.of(t));
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(i -> i.getArgument(0));
        when(usuarioRepository.findByTaxistaId(6L)).thenReturn(Optional.of(cuenta));

        taxistaService.cambiarEstado(6L, EstadoTaxista.HABILITADO);

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    // ───────── Validaciones y fotos ─────────

    private TaxistaRegistroRequest registro() {
        TaxistaRegistroRequest r = new TaxistaRegistroRequest();
        r.setNombres("Carlos");
        r.setApellidos("Quispe");
        r.setTipoDocumento(TipoDocumento.DNI);
        r.setNumeroDocumento("72845190");
        r.setFechaNacimiento(LocalDate.now().minusYears(30));
        r.setCorreoElectronico("carlos@test.com");
        r.setPassword("Taxista123");
        r.setTelefono("+51 987 654 321");
        r.setDomicilio("Av. Los Álamos 123, Cusco");
        r.setPlacaAuto("abc-123");
        return r;
    }

    @Test
    void registrar_RechazaDocumentoQueNoCorrespondeAlTipo() {
        TaxistaRegistroRequest r = registro();
        r.setNumeroDocumento("123");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> taxistaService.registrar(r));
        assertTrue(e.getMessage().contains("DNI"));
        verify(taxistaRepository, never()).save(any(Taxista.class));
    }

    @Test
    void registrar_RechazaMenoresDeEdadYContrasenasDebiles() {
        TaxistaRegistroRequest menor = registro();
        menor.setFechaNacimiento(LocalDate.now().minusYears(16));
        assertThrows(IllegalArgumentException.class, () -> taxistaService.registrar(menor));

        TaxistaRegistroRequest debil = registro();
        debil.setPassword("abcdefgh");
        assertThrows(IllegalArgumentException.class, () -> taxistaService.registrar(debil));
        verify(taxistaRepository, never()).save(any(Taxista.class));
    }

    @Test
    void registrar_AvisaAlTaxistaQueSuSolicitudFueRecibida() {
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(i -> { Taxista t = i.getArgument(0); t.setId(9L); return t; });
        when(passwordEncoder.encode(any())).thenReturn("hash");

        taxistaService.registrar(registro());

        verify(emailService).enviarSolicitudRecibida(any(Taxista.class));
    }

    @Test
    void actualizar_SinFotosEnLaSolicitudConservaLasQueYaTiene() {
        Taxista t = taxista(8L, EstadoTaxista.HABILITADO);
        t.setFotoUrl("data:image/jpeg;base64,AAAA");
        t.setFotoAutoUrl("data:image/jpeg;base64,BBBB");
        when(taxistaRepository.findById(8L)).thenReturn(Optional.of(t));
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(i -> i.getArgument(0));

        TaxistaActualizarRequest r = new TaxistaActualizarRequest();
        r.setNombres("Rosa");
        r.setApellidos("Huaman");
        r.setTipoDocumento(TipoDocumento.DNI);
        r.setNumeroDocumento("45678901");
        r.setFechaNacimiento(LocalDate.now().minusYears(35));
        r.setCorreoElectronico("rosa@test.com");
        r.setTelefono("987654321");
        r.setDomicilio("Calle Mercaderes 45, Cusco");
        r.setPlacaAuto("T4X-101");

        taxistaService.actualizar(8L, r);

        assertEquals("data:image/jpeg;base64,AAAA", t.getFotoUrl());
        assertEquals("data:image/jpeg;base64,BBBB", t.getFotoAutoUrl());
    }
}
