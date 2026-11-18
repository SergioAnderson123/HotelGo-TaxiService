package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.common.ConflictException;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.hotel.HotelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdministradorYPasswordTest {

    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private HotelRepository hotelRepository;
    @Mock
    private EmailService emailService;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private AdministradorController controller;

    @BeforeEach
    void setUp() {
        controller = new AdministradorController(usuarioRepository, hotelRepository, encoder, emailService);
    }

    private AdministradorController.CrearAdministradorRequest solicitud(String password) {
        var r = new AdministradorController.CrearAdministradorRequest();
        r.setNombres("María Elena");
        r.setApellidos("Rojas Vega");
        r.setCorreo("maria@hotel.com");
        r.setPasswordTemporal(password);
        return r;
    }

    // ── Generador ──

    @Test
    void passwordTemporal_tieneLargoYComplejidadSuficientes() {
        for (int i = 0; i < 200; i++) {
            String p = PasswordTemporal.generar();
            assertEquals(10, p.length());
            assertTrue(p.matches("^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$"), p);
        }
        assertNotEquals(PasswordTemporal.generar(), PasswordTemporal.generar());
    }

    // ── Crear administrador ──

    @Test
    void crear_guardaAdminHotelConClaveTemporalHasheadaYEnviaCorreo() {
        when(usuarioRepository.findByCorreoIgnoreCase("maria@hotel.com")).thenReturn(Optional.empty());
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
        when(emailService.correoConfigurado()).thenReturn(true);

        var respuesta = controller.crear(solicitud("Temporal123"));

        assertEquals(201, respuesta.getStatusCode().value());
        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(guardado.capture());
        Usuario u = guardado.getValue();
        assertEquals(Rol.ADMIN_HOTEL, u.getRol());
        assertTrue(u.getDebeCambiarPassword(), "La clave temporal debe obligar a cambiarla");
        assertNotEquals("Temporal123", u.getPasswordHash(), "La clave no se guarda en claro");
        assertTrue(encoder.matches("Temporal123", u.getPasswordHash()));
        verify(emailService).enviarBienvenidaAdministrador(any(Usuario.class), eq("Temporal123"), any(), eq(false));
        assertEquals("Temporal123", respuesta.getBody().passwordTemporal());
    }

    @Test
    void crear_sinClave_generaUnaTemporal() {
        when(usuarioRepository.findByCorreoIgnoreCase(any())).thenReturn(Optional.empty());
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));

        var respuesta = controller.crear(solicitud(null));

        String generada = respuesta.getBody().passwordTemporal();
        assertNotNull(generada);
        assertEquals(10, generada.length());
    }

    @Test
    void crear_rechazaCorreoRepetidoYClaveDebil() {
        when(usuarioRepository.findByCorreoIgnoreCase("maria@hotel.com")).thenReturn(Optional.of(new Usuario()));
        assertThrows(ConflictException.class, () -> controller.crear(solicitud("Temporal123")));

        when(usuarioRepository.findByCorreoIgnoreCase("maria@hotel.com")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> controller.crear(solicitud("corta1")));
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void restablecer_cambiaLaClaveYVuelveAExigirCambio() {
        Usuario u = new Usuario();
        u.setId(7L);
        u.setRol(Rol.ADMIN_HOTEL);
        u.setPasswordHash(encoder.encode("Vieja12345"));
        u.setDebeCambiarPassword(false);
        when(usuarioRepository.findById(7L)).thenReturn(Optional.of(u));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));

        var r = new AdministradorController.RestablecerRequest();
        r.setPasswordTemporal("Nueva123456");
        controller.restablecer(7L, r);

        assertTrue(u.getDebeCambiarPassword());
        assertTrue(encoder.matches("Nueva123456", u.getPasswordHash()));
        assertFalse(encoder.matches("Vieja12345", u.getPasswordHash()));
        verify(emailService).enviarBienvenidaAdministrador(eq(u), eq("Nueva123456"), any(), eq(true));
    }

    @Test
    void restablecer_noTocaCuentasQueNoSonAdministradorDeHotel() {
        Usuario taxista = new Usuario();
        taxista.setRol(Rol.TAXISTA);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(taxista));
        assertThrows(com.hotelgo.taxiservice.common.ResourceNotFoundException.class,
                () -> controller.restablecer(1L, null));
    }

    // ── Filtro de cambio obligatorio ──

    private MockHttpServletResponse pasar(MockHttpServletRequest req) throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        new CambioPasswordObligatorioFilter().doFilter(req, res, new MockFilterChain());
        return res;
    }

    private MockHttpServletRequest peticion(String uri, boolean debeCambiar) {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", uri);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthController.SESSION_DEBE_CAMBIAR_PASSWORD, debeCambiar);
        req.setSession(session);
        return req;
    }

    @Test
    void filtro_conClaveTemporalRedirigeLasPaginasYBloqueaLaApi() throws Exception {
        MockHttpServletResponse pagina = pasar(peticion("/viajes", true));
        assertEquals(302, pagina.getStatus());
        assertEquals("/cambiar-password", pagina.getRedirectedUrl());

        MockHttpServletResponse api = pasar(peticion("/api/taxistas", true));
        assertEquals(403, api.getStatus());
        assertTrue(api.getContentAsString().contains("debeCambiarPassword"));
    }

    @Test
    void filtro_dejaPasarLaPantallaDeCambioElLogoutYLosEstaticos() throws Exception {
        for (String uri : new String[]{"/cambiar-password", "/api/auth/cambiar-password", "/logout", "/css/hotelgo.css", "/js/validaciones.js"}) {
            MockHttpServletResponse res = pasar(peticion(uri, true));
            assertEquals(200, res.getStatus(), uri);
            assertNull(res.getRedirectedUrl(), uri);
        }
    }

    @Test
    void filtro_sinClaveTemporalNoInterfiere() throws Exception {
        assertEquals(200, pasar(peticion("/viajes", false)).getStatus());
        assertEquals(200, pasar(new MockHttpServletRequest("GET", "/viajes")).getStatus());
    }

    // ── Crear superadmins ──

    @Test
    void crear_conRolSuperadminNoAsociaHotelNiLoValida() {
        when(usuarioRepository.findByCorreoIgnoreCase(any())).thenReturn(Optional.empty());
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
        var r = solicitud("Temporal123");
        r.setRol(Rol.SUPERADMIN);
        r.setHotelId(99L);

        controller.crear(r);

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(guardado.capture());
        assertEquals(Rol.SUPERADMIN, guardado.getValue().getRol());
        assertNull(guardado.getValue().getHotelId());
        assertTrue(guardado.getValue().getDebeCambiarPassword());
        verify(hotelRepository, never()).findById(any());
    }

    @Test
    void crear_rechazaRolesQueNoSonDeAdministracion() {
        var r = solicitud("Temporal123");
        r.setRol(Rol.TAXISTA);
        assertThrows(IllegalArgumentException.class, () -> controller.crear(r));
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void desactivar_noPermiteDejarSinSuperadminActivo() {
        Usuario unico = new Usuario();
        unico.setRol(Rol.SUPERADMIN);
        unico.setActivo(true);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(unico));
        when(usuarioRepository.countByRolAndActivo(Rol.SUPERADMIN, true)).thenReturn(1L);

        assertThrows(ConflictException.class,
                () -> controller.cambiarActivo(1L, new AdministradorController.ActivoRequest(false)));
        assertTrue(unico.getActivo());
    }

    @Test
    void desactivar_unSuperadminCuandoHayOtroActivoSiSePermite() {
        Usuario uno = new Usuario();
        uno.setRol(Rol.SUPERADMIN);
        uno.setActivo(true);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(uno));
        when(usuarioRepository.countByRolAndActivo(Rol.SUPERADMIN, true)).thenReturn(2L);
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));

        controller.cambiarActivo(2L, new AdministradorController.ActivoRequest(false));

        assertFalse(uno.getActivo());
    }
}
