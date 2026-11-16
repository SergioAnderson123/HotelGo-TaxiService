package com.hotelgo.taxiservice.auth;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.LinkedHashMap;
import java.util.Map;

/** Expone el superadmin logueado (desde la BD) y la configuración de Firebase a todas las vistas. */
@ControllerAdvice(assignableTypes = com.hotelgo.taxiservice.web.WebController.class)
@RequiredArgsConstructor
public class AdminAdvice {

    private final UsuarioRepository usuarioRepository;

    @Value("${hotelgo.firebase.api-key:}")
    private String firebaseApiKey;

    @Value("${hotelgo.firebase.auth-domain:}")
    private String firebaseAuthDomain;

    @Value("${hotelgo.firebase.database-url:}")
    private String firebaseDatabaseUrl;

    @Value("${hotelgo.firebase.project-id:}")
    private String firebaseProjectId;

    @Value("${hotelgo.firebase.storage-bucket:}")
    private String firebaseStorageBucket;

    @Value("${hotelgo.firebase.messaging-sender-id:}")
    private String firebaseMessagingSenderId;

    @Value("${hotelgo.firebase.app-id:}")
    private String firebaseAppId;

    @ModelAttribute("adminActual")
    public Usuario adminActual(HttpSession session) {
        if (session == null) return null;
        Object u = session.getAttribute("usuario");
        if (u instanceof Usuario usuario && usuario.getRol() == Rol.SUPERADMIN) {
            return usuario;
        }
        Object id = session.getAttribute(AuthController.SESSION_ADMIN);
        return id instanceof Long l ? usuarioRepository.findById(l).orElse(null) : null;
    }

    @ModelAttribute("firebaseConfig")
    public Map<String, String> firebaseConfig() {
        Map<String, String> cfg = new LinkedHashMap<>();
        cfg.put("apiKey", firebaseApiKey != null ? firebaseApiKey.trim() : "");
        cfg.put("authDomain", firebaseAuthDomain != null ? firebaseAuthDomain.trim() : "");
        cfg.put("databaseURL", firebaseDatabaseUrl != null ? firebaseDatabaseUrl.trim() : "");
        cfg.put("projectId", firebaseProjectId != null ? firebaseProjectId.trim() : "");
        cfg.put("storageBucket", firebaseStorageBucket != null ? firebaseStorageBucket.trim() : "");
        cfg.put("messagingSenderId", firebaseMessagingSenderId != null ? firebaseMessagingSenderId.trim() : "");
        cfg.put("appId", firebaseAppId != null ? firebaseAppId.trim() : "");
        return cfg;
    }
}