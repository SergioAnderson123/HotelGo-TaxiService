package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminInitializerResetTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AdminInitializer init = new AdminInitializer(usuarios, mock(TaxistaRepository.class), encoder);

    private Usuario superadmin() {
        Usuario u = new Usuario();
        u.setRol(Rol.SUPERADMIN);
        u.setCorreo("superadmin@hotelgo.com");
        u.setPasswordHash(encoder.encode("ClaveVieja1"));
        u.setActivo(false);
        u.setDebeCambiarPassword(true);
        return u;
    }

    private void configurar(boolean reset, String clave) {
        ReflectionTestUtils.setField(init, "resetPassword", reset);
        ReflectionTestUtils.setField(init, "adminPassword", clave);
        ReflectionTestUtils.setField(init, "adminEmail", "superadmin@hotelgo.com");
    }

    @Test
    void conBanderaRestableceLaClaveYReactivaLaCuenta() {
        Usuario u = superadmin();
        when(usuarios.findByCorreoIgnoreCase("superadmin@hotelgo.com")).thenReturn(Optional.of(u));
        configurar(true, "ClaveNueva2");

        init.restablecerClaveSiSePidio();

        assertTrue(encoder.matches("ClaveNueva2", u.getPasswordHash()));
        assertTrue(u.getActivo());
        assertFalse(u.getDebeCambiarPassword());
        verify(usuarios).save(u);
    }

    @Test
    void sinBanderaNoTocaNada() {
        configurar(false, "ClaveNueva2");
        init.restablecerClaveSiSePidio();
        verify(usuarios, never()).save(any());
    }

    @Test
    void sinClaveONoSuperadminNoCambiaNada() {
        configurar(true, "");
        init.restablecerClaveSiSePidio();
        Usuario taxista = superadmin();
        taxista.setRol(Rol.TAXISTA);
        when(usuarios.findByCorreoIgnoreCase("superadmin@hotelgo.com")).thenReturn(Optional.of(taxista));
        configurar(true, "ClaveNueva2");
        init.restablecerClaveSiSePidio();
        verify(usuarios, never()).save(any());
    }
}
