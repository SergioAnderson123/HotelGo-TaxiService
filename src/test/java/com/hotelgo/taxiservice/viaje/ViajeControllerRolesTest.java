package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.auth.AuthController;
import com.hotelgo.taxiservice.auth.JwtService;
import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.viaje.dto.AccionTaxistaRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Verifica en el controlador que cada rol solo llegue a lo que le corresponde (Fase 2). */
class ViajeControllerRolesTest {

    private ViajeService service;
    private ViajeController controller;

    @BeforeEach
    void setUp() {
        service = mock(ViajeService.class);
        controller = new ViajeController(service);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void autenticar(Rol rol, Long taxistaId, String uid) {
        autenticar(rol, taxistaId, uid, null);
    }

    private static void autenticar(Rol rol, Long taxistaId, String uid, Long hotelId) {
        JwtService.JwtClaims claims = new JwtService.JwtClaims("x@x.com", null, rol, taxistaId, "X", 1L, 9_999_999_999L, uid, hotelId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(claims, null, List.of()));
    }

    private static MockHttpSession sesionDeAdminHotel(long hotelId) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute(AuthController.SESSION_HOTEL, hotelId);
        return s;
    }

    private static MockHttpSession sesionDeTaxista(long taxistaId) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute(AuthController.SESSION_TAXISTA, taxistaId);
        return s;
    }

    private static MockHttpSession sesionDeAdmin() {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute(AuthController.SESSION_ADMIN, 1L);
        return s;
    }

    // ---- listado ----

    @Test
    void taxistaConToken_ListarUsaElFiltroDeTaxista() {
        autenticar(Rol.TAXISTA, 7L, "uid-t");
        controller.listar(EstadoViaje.SOLICITADO, null, null);
        verify(service).listarParaTaxista(7L, EstadoViaje.SOLICITADO, null);
        verify(service, never()).listar(any(), any());
    }

    @Test
    void huespedConToken_SoloVeLosSuyos() {
        autenticar(Rol.CLIENTE, null, "uid-h");
        controller.listar(null, 99L, null);
        verify(service).listarDeCliente("uid-h", null);
        verify(service, never()).listar(any(), any());
    }

    @Test
    void taxistaConSesionWeb_TambienQuedaRestringido() {
        controller.listar(null, 2L, sesionDeTaxista(7L));
        verify(service).listarParaTaxista(7L, null, 2L);
        verify(service, never()).listar(any(), any());
    }

    @Test
    void superadminConSesionWeb_VeTodo() {
        controller.listar(null, null, sesionDeAdmin());
        verify(service).listar(null, null);
    }

    // ---- detalle ----

    @Test
    void taxistaConToken_ObtenerVerificaAcceso() {
        autenticar(Rol.TAXISTA, 7L, "uid-t");
        doThrow(new ForbiddenException("no")).when(service).verificarAccesoTaxista(10L, 7L);
        assertThrows(ForbiddenException.class, () -> controller.obtener(10L, null));
    }

    @Test
    void taxistaConSesionWeb_ObtenerVerificaAcceso() {
        doThrow(new ForbiddenException("no")).when(service).verificarAccesoTaxista(10L, 7L);
        assertThrows(ForbiddenException.class, () -> controller.obtener(10L, sesionDeTaxista(7L)));
    }

    // ---- acciones de conductor ----

    @Test
    void taxistaConToken_NoPuedeSuplantarAOtro() {
        autenticar(Rol.TAXISTA, 7L, "uid-t");
        AccionTaxistaRequest.Aceptar req = new AccionTaxistaRequest.Aceptar();
        req.setTaxistaId(8L);
        assertThrows(ForbiddenException.class, () -> controller.aceptar(10L, req, null));
        verify(service, never()).aceptar(any(), any());
    }

    @Test
    void taxistaConToken_SinTaxistaIdEnBody_LoDeduceDelToken() {
        autenticar(Rol.TAXISTA, 7L, "uid-t");
        controller.aceptar(10L, null, null);
        ArgumentCaptor<AccionTaxistaRequest.Aceptar> cap = ArgumentCaptor.forClass(AccionTaxistaRequest.Aceptar.class);
        verify(service).aceptar(eq(10L), cap.capture());
        assertEquals(7L, cap.getValue().getTaxistaId());
    }

    @Test
    void taxistaConSesionWeb_NoPuedeSuplantarAOtro() {
        AccionTaxistaRequest.Finalizar req = new AccionTaxistaRequest.Finalizar();
        req.setTaxistaId(8L);
        req.setCodigoQr("TX-ABC");
        assertThrows(ForbiddenException.class, () -> controller.finalizar(10L, req, sesionDeTaxista(7L)));
        verify(service, never()).finalizar(any(), any());
    }

    @Test
    void huespedConToken_NoEjecutaAccionesDeConductor() {
        autenticar(Rol.CLIENTE, null, "uid-h");
        AccionTaxistaRequest.Aceptar req = new AccionTaxistaRequest.Aceptar();
        req.setTaxistaId(7L);
        assertThrows(ForbiddenException.class, () -> controller.aceptar(10L, req, null));
    }

    @Test
    void superadminConSesionWeb_PuedeActuarConTaxistaIdEnBody() {
        AccionTaxistaRequest.Aceptar req = new AccionTaxistaRequest.Aceptar();
        req.setTaxistaId(8L);
        controller.aceptar(10L, req, sesionDeAdmin());
        ArgumentCaptor<AccionTaxistaRequest.Aceptar> cap = ArgumentCaptor.forClass(AccionTaxistaRequest.Aceptar.class);
        verify(service).aceptar(eq(10L), cap.capture());
        assertEquals(8L, cap.getValue().getTaxistaId());
    }

    @Test
    void taxistaConSesionWeb_NoPuedeCancelar() {
        assertThrows(ForbiddenException.class, () -> controller.cancelar(10L, sesionDeTaxista(7L)));
        verify(service, never()).cancelar(any());
    }

    // ---- admin de hotel (ADMIN_HOTEL) ----

    @Test
    void adminHotelConToken_ListarUsaElFiltroDeSuHotel() {
        autenticar(Rol.ADMIN_HOTEL, null, "uid-ah", 3L);
        controller.listar(EstadoViaje.SOLICITADO, null, null, null);
        verify(service).listarParaHotel(3L, EstadoViaje.SOLICITADO, null);
        verify(service, never()).listar(any(), any());
    }

    @Test
    void adminHotelConSesionWeb_ListarUsaElFiltroDeSuHotel() {
        controller.listar(null, null, 3L, sesionDeAdminHotel(3L));
        verify(service).listarParaHotel(3L, null, 3L);
        verify(service, never()).listar(any(), any());
    }

    @Test
    void adminHotelConToken_ObtenerYCancelarVerificanAccesoAlHotel() {
        autenticar(Rol.ADMIN_HOTEL, null, "uid-ah", 3L);
        doThrow(new ForbiddenException("no")).when(service).verificarAccesoHotel(10L, 3L);
        assertThrows(ForbiddenException.class, () -> controller.obtener(10L, null));
        assertThrows(ForbiddenException.class, () -> controller.cancelar(10L, null));
        verify(service, never()).cancelar(any());
    }

    @Test
    void adminHotelConToken_NoEjecutaAccionesDeConductor() {
        autenticar(Rol.ADMIN_HOTEL, null, "uid-ah", 3L);
        AccionTaxistaRequest.Aceptar req = new AccionTaxistaRequest.Aceptar();
        req.setTaxistaId(7L);
        assertThrows(ForbiddenException.class, () -> controller.aceptar(10L, req, null));
        verify(service, never()).aceptar(any(), any());
    }
}
