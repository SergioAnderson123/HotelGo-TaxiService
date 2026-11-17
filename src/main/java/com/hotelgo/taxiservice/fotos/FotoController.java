package com.hotelgo.taxiservice.fotos;

import com.hotelgo.taxiservice.auth.JwtAuthenticationFilter;
import com.hotelgo.taxiservice.auth.JwtService;
import com.hotelgo.taxiservice.common.ForbiddenException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Subida de fotos a S3. El cliente pide una subida firmada, envia el archivo directo a S3 (no pasa por la EC2) y
 * usa la {@code publicUrl} devuelta en fotoUrl / fotoAutoUrl.
 */
@RestController
@RequestMapping("/api/fotos")
public class FotoController {

    @Getter
    @Setter
    public static class PresignRequest {
        /** perfil | vehiculo */
        @NotBlank
        private String tipo;
        /** image/jpeg, image/png o image/webp */
        @NotBlank
        private String contentType;
    }

    private final FotoGateway gateway;
    private final FotoMigracionService migracion;

    public FotoController(FotoGateway gateway, FotoMigracionService migracion) {
        this.gateway = gateway;
        this.migracion = migracion;
    }

    /** Requiere cuenta de Firebase (ID token): las fotos quedan en una carpeta propia de ese UID. */
    @PostMapping("/presign")
    public ResponseEntity<Map<String, Object>> presign(@Valid @RequestBody PresignRequest request) {
        String uid = JwtAuthenticationFilter.obtenerClaimsActuales()
                .map(JwtService.JwtClaims::firebaseUid)
                .filter(u -> u != null && !u.isBlank())
                .orElseThrow(() -> new ForbiddenException("Subir fotos requiere iniciar sesión con Firebase"));
        return ResponseEntity.ok(gateway.presign(uid, request.getTipo(), request.getContentType()));
    }

    /** Solo el superadmin (ver WebSecurityConfig): mueve a S3 las fotos que estaban en base64. */
    @PostMapping("/migrar")
    public ResponseEntity<FotoMigracionService.Resultado> migrar() {
        return ResponseEntity.ok(migracion.migrar());
    }
}
