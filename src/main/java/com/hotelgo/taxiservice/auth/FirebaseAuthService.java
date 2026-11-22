package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.hotel.EstadoHotel;
import com.hotelgo.taxiservice.hotel.Hotel;
import com.hotelgo.taxiservice.hotel.HotelRepository;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Traduce una identidad de Firebase a los roles de la API. El rol lo decide el servidor:
 * <ol>
 *   <li>UID vinculado a un taxista → TAXISTA</li>
 *   <li>Correo VERIFICADO de un superadmin → SUPERADMIN</li>
 *   <li>Correo VERIFICADO de un administrador de hotel (tabla usuarios o hotel activo) → ADMIN_HOTEL</li>
 *   <li>Correo VERIFICADO de un taxista registrado en la web → TAXISTA (y se vincula el UID)</li>
 *   <li>Cualquier otra cuenta → CLIENTE (huésped)</li>
 * </ol>
 * Los roles por correo exigen {@code email_verified}: Firebase deja registrar cuentas con un correo ajeno sin verificarlo.
 */
@Service
public class FirebaseAuthService {

    private final TaxistaRepository taxistaRepository;
    private final UsuarioRepository usuarioRepository;
    private HotelRepository hotelRepository;

    public FirebaseAuthService(TaxistaRepository taxistaRepository, UsuarioRepository usuarioRepository) {
        this.taxistaRepository = taxistaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Autowired(required = false)
    public void setHotelRepository(HotelRepository hotelRepository) {
        this.hotelRepository = hotelRepository;
    }

    /** Administrador de hotel que solo existe en Firestore (app móvil). Opcional: sin él (pruebas) no se consulta. */
    private FirestoreAdminLookup firestoreAdmin;

    @Autowired(required = false)
    public void setFirestoreAdmin(FirestoreAdminLookup firestoreAdmin) {
        this.firestoreAdmin = firestoreAdmin;
    }

    public JwtService.JwtClaims resolver(FirebaseTokenService.FirebaseIdentity id) {
        return resolver(id, null);
    }

    /**
     * @param idToken el ID token de Firebase de la petición; con él se reconoce al administrador de hotel creado
     *                en la app (ver {@link FirestoreAdminLookup}). {@code null} omite esa consulta.
     */
    public JwtService.JwtClaims resolver(FirebaseTokenService.FirebaseIdentity id, String idToken) {
        String correo = id.email() != null ? id.email() : "";
        String nombre = id.nombre() != null ? id.nombre() : "";

        Optional<Taxista> porUid = taxistaRepository.findByFirebaseUid(id.uid());
        if (porUid.isPresent()) {
            return claims(id, correo, nombre, Rol.TAXISTA, usuarioDe(porUid.get()), porUid.get().getId(), null);
        }
        if (id.emailVerified() && !correo.isBlank()) {
            Optional<Usuario> usuario = usuarioRepository.findByCorreoIgnoreCase(correo)
                    .filter(u -> Boolean.TRUE.equals(u.getActivo()));
            if (usuario.isPresent() && usuario.get().getRol() == Rol.SUPERADMIN) {
                return claims(id, correo, nombre, Rol.SUPERADMIN, usuario.get().getId(), null, null);
            }
            if (usuario.isPresent() && usuario.get().getRol() == Rol.ADMIN_HOTEL) {
                Long hotelId = usuario.get().getHotelId();
                if (hotelId == null && hotelRepository != null) {
                    hotelId = hotelRepository.findByCorreoIgnoreCase(correo).map(Hotel::getId).orElse(null);
                }
                return claims(id, correo, nombre, Rol.ADMIN_HOTEL, usuario.get().getId(), null, hotelId);
            }
            if (hotelRepository != null) {
                Optional<Hotel> hotel = hotelRepository.findByCorreoIgnoreCase(correo)
                        .filter(h -> h.getEstado() == EstadoHotel.ACTIVO);
                if (hotel.isPresent()) {
                    return claims(id, correo, nombre, Rol.ADMIN_HOTEL, null, null, hotel.get().getId());
                }
            }
            Optional<Taxista> porCorreo = taxistaRepository.findByCorreoElectronicoIgnoreCase(correo);
            if (porCorreo.isPresent()) {
                Taxista t = porCorreo.get();
                if (t.getFirebaseUid() == null || t.getFirebaseUid().isBlank()) {
                    t.setFirebaseUid(id.uid());
                    t = taxistaRepository.save(t);
                }
                return claims(id, correo, nombre, Rol.TAXISTA, usuarioDe(t), t.getId(), null);
            }
        }
        if (firestoreAdmin != null && idToken != null) {
            Optional<FirestoreAdminLookup.AdminDeHotel> admin = firestoreAdmin.buscar(id.uid(), id.email(), idToken);
            if (admin.isPresent()) {
                return claims(id, correo, nombre, Rol.ADMIN_HOTEL, null, null, admin.get().hotelId());
            }
        }
        return claims(id, correo, nombre, Rol.CLIENTE, null, null, null);
    }

    private Long usuarioDe(Taxista t) {
        return usuarioRepository.findByTaxistaId(t.getId()).map(Usuario::getId).orElse(null);
    }

    private static JwtService.JwtClaims claims(FirebaseTokenService.FirebaseIdentity id, String correo, String nombre,
                                               Rol rol, Long usuarioId, Long taxistaId, Long hotelId) {
        return new JwtService.JwtClaims(correo, usuarioId, rol, taxistaId, nombre, id.iat(), id.exp(), id.uid(), hotelId);
    }
}
