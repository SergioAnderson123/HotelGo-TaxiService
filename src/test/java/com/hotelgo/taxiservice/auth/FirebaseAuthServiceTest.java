package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** El rol lo decide el servidor; un correo sin verificar nunca debe otorgar privilegios. */
@ExtendWith(MockitoExtension.class)
class FirebaseAuthServiceTest {

    @Mock
    private TaxistaRepository taxistaRepository;
    @Mock
    private UsuarioRepository usuarioRepository;

    private FirebaseAuthService servicio;

    @BeforeEach
    void setUp() {
        servicio = new FirebaseAuthService(taxistaRepository, usuarioRepository);
    }

    private static FirebaseTokenService.FirebaseIdentity id(String uid, String email, boolean verificado) {
        return new FirebaseTokenService.FirebaseIdentity(uid, email, verificado, "Nombre", 1L, 2L);
    }

    private static Taxista taxista(long id, String correo, String uid) {
        Taxista t = new Taxista();
        t.setId(id);
        t.setCorreoElectronico(correo);
        t.setFirebaseUid(uid);
        return t;
    }

    @Test
    void uidVinculadoEsTaxista() {
        when(taxistaRepository.findByFirebaseUid("u1")).thenReturn(Optional.of(taxista(7, "t@x.com", "u1")));
        when(usuarioRepository.findByTaxistaId(7L)).thenReturn(Optional.empty());

        JwtService.JwtClaims c = servicio.resolver(id("u1", "t@x.com", false));

        assertEquals(Rol.TAXISTA, c.rol());
        assertEquals(7L, c.taxistaId());
        assertEquals("u1", c.firebaseUid());
    }

    @Test
    void correoVerificadoDeSuperadminEsSuperadmin() {
        Usuario admin = new Usuario();
        admin.setId(1L);
        admin.setRol(Rol.SUPERADMIN);
        admin.setActivo(true);
        when(taxistaRepository.findByFirebaseUid("u2")).thenReturn(Optional.empty());
        when(usuarioRepository.findByCorreoIgnoreCase("admin@x.com")).thenReturn(Optional.of(admin));

        JwtService.JwtClaims c = servicio.resolver(id("u2", "admin@x.com", true));

        assertEquals(Rol.SUPERADMIN, c.rol());
        assertEquals(1L, c.usuarioId());
    }

    @Test
    void correoVerificadoDeAdminHotelResuelveRolYHotelId() {
        Usuario adminHotel = new Usuario();
        adminHotel.setId(4L);
        adminHotel.setRol(Rol.ADMIN_HOTEL);
        adminHotel.setHotelId(12L);
        adminHotel.setActivo(true);
        when(taxistaRepository.findByFirebaseUid("u6")).thenReturn(Optional.empty());
        when(usuarioRepository.findByCorreoIgnoreCase("reservas@kunturwasi.com")).thenReturn(Optional.of(adminHotel));

        JwtService.JwtClaims c = servicio.resolver(id("u6", "reservas@kunturwasi.com", true));

        assertEquals(Rol.ADMIN_HOTEL, c.rol());
        assertEquals(4L, c.usuarioId());
        assertEquals(12L, c.hotelId());
    }

    @Test
    void correoSinVerificarNoOtorgaPrivilegios() {
        when(taxistaRepository.findByFirebaseUid("u3")).thenReturn(Optional.empty());

        JwtService.JwtClaims c = servicio.resolver(id("u3", "admin@x.com", false));

        assertEquals(Rol.CLIENTE, c.rol());
        verify(usuarioRepository, never()).findByCorreoIgnoreCase(any());
        verify(taxistaRepository, never()).save(any());
    }

    @Test
    void correoVerificadoDeTaxistaVinculaElUid() {
        Taxista t = taxista(9, "chofer@x.com", null);
        when(taxistaRepository.findByFirebaseUid("u4")).thenReturn(Optional.empty());
        when(usuarioRepository.findByCorreoIgnoreCase("chofer@x.com")).thenReturn(Optional.empty());
        when(taxistaRepository.findByCorreoElectronicoIgnoreCase("chofer@x.com")).thenReturn(Optional.of(t));
        when(taxistaRepository.save(any(Taxista.class))).thenAnswer(inv -> inv.getArgument(0));
        when(usuarioRepository.findByTaxistaId(9L)).thenReturn(Optional.empty());

        JwtService.JwtClaims c = servicio.resolver(id("u4", "chofer@x.com", true));

        assertEquals(Rol.TAXISTA, c.rol());
        assertEquals("u4", t.getFirebaseUid());
        verify(taxistaRepository).save(t);
    }

    @Test
    void cuentaDesconocidaEsCliente() {
        when(taxistaRepository.findByFirebaseUid("u5")).thenReturn(Optional.empty());
        when(usuarioRepository.findByCorreoIgnoreCase("huesped@x.com")).thenReturn(Optional.empty());
        when(taxistaRepository.findByCorreoElectronicoIgnoreCase("huesped@x.com")).thenReturn(Optional.empty());

        JwtService.JwtClaims c = servicio.resolver(id("u5", "huesped@x.com", true));

        assertEquals(Rol.CLIENTE, c.rol());
        assertNull(c.taxistaId());
        assertNull(c.usuarioId());
    }
}
