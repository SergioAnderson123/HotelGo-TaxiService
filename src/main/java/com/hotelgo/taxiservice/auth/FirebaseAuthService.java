package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Traduce una identidad de Firebase a los roles de la API. El rol lo decide el servidor:
 * <ol>
 *   <li>UID vinculado a un taxista → TAXISTA</li>
 *   <li>Correo VERIFICADO de un superadmin → SUPERADMIN</li>
 *   <li>Correo VERIFICADO de un taxista registrado en la web → TAXISTA (y se vincula el UID)</li>
 *   <li>Cualquier otra cuenta → CLIENTE (huésped)</li>
 * </ol>
 * Los roles por correo exigen {@code email_verified}: Firebase deja registrar cuentas con un correo ajeno sin verificarlo.
 */
@Service
public class FirebaseAuthService {

    private final TaxistaRepository taxistaRepository;
    private final UsuarioRepository usuarioRepository;

    public FirebaseAuthService(TaxistaRepository taxistaRepository, UsuarioRepository usuarioRepository) {
        this.taxistaRepository = taxistaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    public JwtService.JwtClaims resolver(FirebaseTokenService.FirebaseIdentity id) {
        String correo = id.email() != null ? id.email() : "";
        String nombre = id.nombre() != null ? id.nombre() : "";

        Optional<Taxista> porUid = taxistaRepository.findByFirebaseUid(id.uid());
        if (porUid.isPresent()) {
            return claims(id, correo, nombre, Rol.TAXISTA, usuarioDe(porUid.get()), porUid.get().getId());
        }
        if (id.emailVerified() && !correo.isBlank()) {
            Optional<Usuario> admin = usuarioRepository.findByCorreoIgnoreCase(correo)
                    .filter(u -> u.getRol() == Rol.SUPERADMIN && Boolean.TRUE.equals(u.getActivo()));
            if (admin.isPresent()) {
                return claims(id, correo, nombre, Rol.SUPERADMIN, admin.get().getId(), null);
            }
            Optional<Taxista> porCorreo = taxistaRepository.findByCorreoElectronicoIgnoreCase(correo);
            if (porCorreo.isPresent()) {
                Taxista t = porCorreo.get();
                if (t.getFirebaseUid() == null || t.getFirebaseUid().isBlank()) {
                    t.setFirebaseUid(id.uid());
                    t = taxistaRepository.save(t);
                }
                return claims(id, correo, nombre, Rol.TAXISTA, usuarioDe(t), t.getId());
            }
        }
        return claims(id, correo, nombre, Rol.CLIENTE, null, null);
    }

    private Long usuarioDe(Taxista t) {
        return usuarioRepository.findByTaxistaId(t.getId()).map(Usuario::getId).orElse(null);
    }

    private static JwtService.JwtClaims claims(FirebaseTokenService.FirebaseIdentity id, String correo, String nombre,
                                               Rol rol, Long usuarioId, Long taxistaId) {
        return new JwtService.JwtClaims(correo, usuarioId, rol, taxistaId, nombre, id.iat(), id.exp(), id.uid());
    }
}
