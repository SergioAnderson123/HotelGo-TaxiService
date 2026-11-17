package com.hotelgo.taxiservice.push;

import com.hotelgo.taxiservice.auth.JwtService;
import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.common.ForbiddenException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Un token FCM queda siempre asociado a la cuenta de Firebase de quien lo registra. */
@ExtendWith(MockitoExtension.class)
class DispositivoControllerTest {

    @Mock
    private DispositivoRepository repository;

    private DispositivoController controller;

    @BeforeEach
    void setUp() {
        controller = new DispositivoController(repository);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void iniciarSesion(String firebaseUid) {
        JwtService.JwtClaims claims = new JwtService.JwtClaims("a@x.com", null, Rol.CLIENTE, null, "A", 1L, 2L, firebaseUid);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(claims, null, List.of()));
    }

    private static DispositivoController.RegistroRequest request(String token) {
        DispositivoController.RegistroRequest r = new DispositivoController.RegistroRequest();
        r.setFcmToken(token);
        return r;
    }

    @Test
    void registraUnTokenNuevoParaElUsuarioActual() {
        iniciarSesion("uid-A");
        when(repository.findByFcmToken("tok")).thenReturn(Optional.empty());

        controller.registrar(request("tok"));

        ArgumentCaptor<Dispositivo> c = ArgumentCaptor.forClass(Dispositivo.class);
        verify(repository).save(c.capture());
        assertEquals("uid-A", c.getValue().getFirebaseUid());
        assertEquals("tok", c.getValue().getFcmToken());
        assertEquals("ANDROID", c.getValue().getPlataforma());
    }

    @Test
    void unTokenYaRegistradoPasaALaCuentaQueInicioSesion() {
        // mismo telefono, otra cuenta: el token deja de avisar a la anterior
        iniciarSesion("uid-B");
        Dispositivo existente = new Dispositivo();
        existente.setFcmToken("tok");
        existente.setFirebaseUid("uid-A");
        when(repository.findByFcmToken("tok")).thenReturn(Optional.of(existente));

        controller.registrar(request("tok"));

        assertEquals("uid-B", existente.getFirebaseUid());
        verify(repository).save(existente);
    }

    @Test
    void sinCuentaDeFirebaseSeRechaza() {
        JwtService.JwtClaims web = new JwtService.JwtClaims("admin@x.com", 1L, Rol.SUPERADMIN, null, "Admin", 1L, 2L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(web, null, List.of()));

        assertThrows(ForbiddenException.class, () -> controller.registrar(request("tok")));
        verify(repository, never()).save(any());
    }

    @Test
    void soloSeBorraElTokenDeLaPropiaCuenta() {
        iniciarSesion("uid-A");

        controller.eliminar("tok");

        verify(repository).deleteByFcmTokenAndFirebaseUid("tok", "uid-A");
    }
}
