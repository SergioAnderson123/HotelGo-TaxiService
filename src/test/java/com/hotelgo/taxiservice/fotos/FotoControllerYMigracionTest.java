package com.hotelgo.taxiservice.fotos;

import com.hotelgo.taxiservice.auth.JwtService;
import com.hotelgo.taxiservice.auth.Rol;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Las subidas quedan en la carpeta del UID de quien las pide; la migracion mueve solo el base64. */
@ExtendWith(MockitoExtension.class)
class FotoControllerYMigracionTest {

    private static final String BASE = "https://hotelgo-fotos.s3.us-east-1.amazonaws.com";
    private static final String PROPIA = BASE + "/pub/u1/0123456789abcdef0123456789abcdef.jpg";

    @Mock
    private FotoGateway gateway;
    @Mock
    private TaxistaRepository taxistaRepository;

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void iniciarSesion(String firebaseUid) {
        JwtService.JwtClaims claims = new JwtService.JwtClaims("a@x.com", null, Rol.CLIENTE, null, "A", 1L, 2L, firebaseUid);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(claims, null, List.of()));
    }

    private FotoController controller() {
        FotoMigracionService migracion = new FotoMigracionService(taxistaRepository, gateway, new FotoUrlPolicy(BASE, true, true));
        return new FotoController(gateway, migracion);
    }

    private static FotoController.PresignRequest pedido(String tipo, String contentType) {
        FotoController.PresignRequest r = new FotoController.PresignRequest();
        r.setTipo(tipo);
        r.setContentType(contentType);
        return r;
    }

    @Test
    void presignUsaElUidDeFirebaseDeQuienLlama() {
        iniciarSesion("uid-abc");
        when(gateway.presign("uid-abc", "perfil", "image/png")).thenReturn(Map.of("publicUrl", "https://x"));

        var r = controller().presign(pedido("perfil", "image/png"));

        assertEquals(200, r.getStatusCode().value());
        assertEquals("https://x", r.getBody().get("publicUrl"));
    }

    @Test
    void presignSinCuentaDeFirebaseEs403() {
        assertThrows(ForbiddenException.class, () -> controller().presign(pedido("perfil", "image/png")));
        iniciarSesion(null);
        assertThrows(ForbiddenException.class, () -> controller().presign(pedido("perfil", "image/png")));
        verifyNoInteractions(gateway);
    }

    private static Taxista taxista(long id, String uid, String foto, String fotoAuto) {
        Taxista t = new Taxista();
        t.setId(id);
        t.setFirebaseUid(uid);
        t.setFotoUrl(foto);
        t.setFotoAutoUrl(fotoAuto);
        return t;
    }

    @Test
    void migrarSubeSoloLasFotosEnBase64YGuardaLaUrl() {
        Taxista a = taxista(1, "uid-a", "data:image/jpeg;base64,AAAA", PROPIA);
        Taxista b = taxista(2, null, "https://externo.com/f.jpg", "data:image/png;base64,BBBB");
        when(taxistaRepository.findAll()).thenReturn(List.of(a, b));
        when(gateway.disponible()).thenReturn(true);
        when(gateway.subir(eq("uid-a"), eq("perfil"), any())).thenReturn(Map.of("publicUrl", BASE + "/pub/uid-a/" + "a".repeat(32) + ".jpg"));
        when(gateway.subir(eq("t2"), eq("vehiculo"), any())).thenReturn(Map.of("publicUrl", BASE + "/pub/t2/" + "b".repeat(32) + ".jpg"));

        var res = controller().migrar().getBody();

        assertEquals(2, res.migradas());
        assertEquals(0, res.fallidas());
        assertEquals(1, res.yaMigradas());
        assertTrue(a.getFotoUrl().startsWith(BASE + "/pub/uid-a/"));
        assertEquals(PROPIA, a.getFotoAutoUrl());
        assertEquals("https://externo.com/f.jpg", b.getFotoUrl());
        assertTrue(b.getFotoAutoUrl().startsWith(BASE + "/pub/t2/"));
        verify(taxistaRepository).save(a);
        verify(taxistaRepository).save(b);
    }

    @Test
    void unaFotoQueFallaSeQuedaComoEstabaYLasDemasSiguen() {
        Taxista a = taxista(1, "uid-a", "data:image/jpeg;base64,MALA", "data:image/jpeg;base64,BUENA");
        when(taxistaRepository.findAll()).thenReturn(List.of(a));
        when(gateway.disponible()).thenReturn(true);
        when(gateway.subir(eq("uid-a"), eq("perfil"), any())).thenThrow(new IllegalArgumentException("no es una imagen"));
        when(gateway.subir(eq("uid-a"), eq("vehiculo"), any())).thenReturn(Map.of("publicUrl", PROPIA));

        var res = controller().migrar().getBody();

        assertEquals(1, res.migradas());
        assertEquals(1, res.fallidas());
        assertEquals("data:image/jpeg;base64,MALA", a.getFotoUrl());
        assertEquals(PROPIA, a.getFotoAutoUrl());
    }

    @Test
    void sinAlmacenamientoConfiguradoNoMigra() {
        when(gateway.disponible()).thenReturn(false);
        assertThrows(FotosNoDisponiblesException.class, () -> controller().migrar());
        verifyNoInteractions(taxistaRepository);
    }
}
