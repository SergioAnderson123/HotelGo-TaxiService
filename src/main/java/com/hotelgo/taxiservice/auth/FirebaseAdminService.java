package com.hotelgo.taxiservice.auth;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

/**
 * Firebase Admin SDK del backend. Se usa para que el taxista, que tiene UNA sola contraseña (la de MySQL),
 * tenga también una sesión real de Firebase en la app: el backend valida la contraseña y firma un Custom Token
 * que la app canjea con {@code signInWithCustomToken}.
 *
 * <p>Necesita la clave de cuenta de servicio de Firebase (Configuración del proyecto → Cuentas de servicio →
 * Generar nueva clave privada). Es un SECRETO: nunca va al repositorio. Se entrega con
 * {@code FIREBASE_SERVICE_ACCOUNT_FILE} (ruta al .json en el servidor) o {@code FIREBASE_SERVICE_ACCOUNT_JSON}
 * (el contenido). Si no está definida, el servicio queda desactivado: el login sigue funcionando pero sin
 * {@code firebaseToken}.</p>
 */
@Service
public class FirebaseAdminService {

    private static final Logger LOG = LoggerFactory.getLogger(FirebaseAdminService.class);
    private static final String APP_NAME = "hotelgo-admin";

    private final FirebaseAuth auth;

    @Autowired
    public FirebaseAdminService(
            @Value("${hotelgo.firebase.project-id:}") String projectId,
            @Value("${hotelgo.firebase.service-account-file:}") String archivo,
            @Value("${hotelgo.firebase.service-account-json:}") String json) {
        this.auth = inicializar(projectId, archivo, json);
    }

    /** Para pruebas: inyecta un FirebaseAuth simulado (o null para dejarlo desactivado). */
    FirebaseAdminService(FirebaseAuth auth) {
        this.auth = auth;
    }

    private static FirebaseAuth inicializar(String projectId, String archivo, String json) {
        boolean hayArchivo = archivo != null && !archivo.isBlank();
        boolean hayJson = json != null && !json.isBlank();
        if (!hayArchivo && !hayJson) {
            LOG.warn("FIREBASE_SERVICE_ACCOUNT_FILE/JSON no definido: el login del taxista NO entregara firebaseToken "
                    + "y no se revocaran sesiones de Firebase al deshabilitar.");
            return null;
        }
        try (InputStream clave = hayArchivo
                ? new FileInputStream(archivo.trim())
                : new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))) {
            FirebaseApp app = FirebaseApp.getApps().stream()
                    .filter(a -> APP_NAME.equals(a.getName())).findFirst().orElse(null);
            if (app == null) {
                FirebaseOptions.Builder opciones = FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.fromStream(clave));
                if (projectId != null && !projectId.isBlank()) {
                    opciones.setProjectId(projectId.trim());
                }
                app = FirebaseApp.initializeApp(opciones.build(), APP_NAME);
            }
            LOG.info("Firebase Admin listo: el login del taxista entregara un Custom Token de Firebase.");
            return FirebaseAuth.getInstance(app);
        } catch (IOException | RuntimeException e) {
            LOG.error("No se pudo iniciar Firebase Admin (revisa la clave de cuenta de servicio): {}", e.getMessage());
            return null;
        }
    }

    public boolean habilitado() {
        return auth != null;
    }

    /**
     * Custom Token firmado para {@code uid} con los claims indicados (vale 1 hora para iniciar sesion; la sesion
     * de Firebase que abre se renueva sola). Vacio si Firebase Admin no esta configurado o falla la firma.
     */
    public Optional<String> crearCustomToken(String uid, Map<String, Object> claims) {
        if (auth == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(auth.createCustomToken(uid, claims));
        } catch (FirebaseAuthException | RuntimeException e) {
            LOG.error("No se pudo firmar el Custom Token de Firebase para {}: {}", uid, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Cierra todas las sesiones de Firebase del usuario (invalida sus refresh tokens), p. ej. al deshabilitar a un
     * taxista. Un ID token ya emitido sigue valiendo como maximo 1 hora. Best effort: nunca lanza.
     */
    @Async
    public void revocarSesiones(String uid) {
        if (auth == null || uid == null || uid.isBlank()) {
            return;
        }
        try {
            auth.revokeRefreshTokens(uid);
            LOG.info("Sesiones de Firebase revocadas para {}", uid);
        } catch (FirebaseAuthException | RuntimeException e) {
            // Un usuario que nunca inicio sesion en la app no existe en Firebase: no es un error real
            LOG.warn("No se pudieron revocar las sesiones de Firebase de {}: {}", uid, e.getMessage());
        }
    }
}
