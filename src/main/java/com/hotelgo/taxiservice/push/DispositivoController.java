package com.hotelgo.taxiservice.push;

import com.hotelgo.taxiservice.auth.JwtAuthenticationFilter;
import com.hotelgo.taxiservice.auth.JwtService;
import com.hotelgo.taxiservice.common.ForbiddenException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Registro de los dispositivos de la app para recibir notificaciones push. Requiere una cuenta de Firebase
 * (ID token): el token FCM queda asociado al UID de quien llama.
 */
@RestController
@RequestMapping("/api/dispositivos")
public class DispositivoController {

    @Getter
    @Setter
    public static class RegistroRequest {
        @NotBlank
        @Size(max = 512)
        private String fcmToken;

        @Size(max = 20)
        private String plataforma;
    }

    private final DispositivoRepository dispositivoRepository;

    public DispositivoController(DispositivoRepository dispositivoRepository) {
        this.dispositivoRepository = dispositivoRepository;
    }

    /** Registra (o actualiza) el token FCM del dispositivo. Si el token ya existía, pasa a la cuenta actual. */
    @PostMapping
    public ResponseEntity<Map<String, Object>> registrar(@Valid @RequestBody RegistroRequest request) {
        String uid = uidFirebase();
        Dispositivo d = dispositivoRepository.findByFcmToken(request.getFcmToken()).orElseGet(Dispositivo::new);
        d.setFcmToken(request.getFcmToken());
        d.setFirebaseUid(uid);
        d.setPlataforma(request.getPlataforma() != null && !request.getPlataforma().isBlank()
                ? request.getPlataforma().trim().toUpperCase() : "ANDROID");
        d.setActualizado(LocalDateTime.now());
        dispositivoRepository.save(d);
        return ResponseEntity.ok(Map.of("registrado", true));
    }

    /** Quita el token (al cerrar sesión): solo puede borrar los de su propia cuenta. */
    @DeleteMapping
    public ResponseEntity<Void> eliminar(@RequestParam("token") String token) {
        dispositivoRepository.deleteByFcmTokenAndFirebaseUid(token, uidFirebase());
        return ResponseEntity.noContent().build();
    }

    private static String uidFirebase() {
        return JwtAuthenticationFilter.obtenerClaimsActuales()
                .map(JwtService.JwtClaims::firebaseUid)
                .filter(uid -> uid != null && !uid.isBlank())
                .orElseThrow(() -> new ForbiddenException("Las notificaciones push requieren iniciar sesión con Firebase"));
    }
}
