package com.hotelgo.taxiservice.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

/**
 * Verifica el ID token que Firebase Authentication entrega a la app móvil.
 * Comprueba la firma (claves públicas de Google), el emisor
 * {@code https://securetoken.google.com/<projectId>}, el <i>audience</i> (= projectId) y la vigencia.
 * Si no hay projectId configurado, la verificación queda desactivada.
 */
@Service
public class FirebaseTokenService {

    private static final Logger LOG = LoggerFactory.getLogger(FirebaseTokenService.class);
    public static final String DEFAULT_JWK_URI =
            "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

    /** Identidad ya verificada. {@code emailVerified} importa: solo con correo verificado se asignan roles por correo. */
    public record FirebaseIdentity(String uid, String email, boolean emailVerified, String nombre, long iat, long exp) {}

    private final JwtDecoder decoder;

    @Autowired
    public FirebaseTokenService(
            @Value("${hotelgo.firebase.project-id:}") String projectId,
            @Value("${hotelgo.firebase.jwk-set-uri:" + DEFAULT_JWK_URI + "}") String jwkSetUri) {
        if (projectId == null || projectId.isBlank()) {
            this.decoder = null;
            LOG.warn("FIREBASE_PROJECT_ID no esta definido: la verificacion de tokens de Firebase esta desactivada.");
        } else {
            this.decoder = construirDecoder(projectId.trim(), jwkSetUri);
        }
    }

    /** Para pruebas: permite inyectar un decodificador con claves locales. */
    FirebaseTokenService(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    static NimbusJwtDecoder construirDecoder(String projectId, String jwkSetUri) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(validadores(projectId));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> validadores(String projectId) {
        OAuth2TokenValidator<Jwt> porDefecto = JwtValidators.createDefaultWithIssuer("https://securetoken.google.com/" + projectId);
        OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience() != null && jwt.getAudience().contains(projectId)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "El audience no corresponde al proyecto", null));
        OAuth2TokenValidator<Jwt> subject = jwt -> jwt.getSubject() != null && !jwt.getSubject().isBlank()
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Falta el sujeto (uid)", null));
        return new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(porDefecto, audience, subject);
    }

    public boolean habilitado() {
        return decoder != null;
    }

    /** Devuelve la identidad si el token es un ID token de Firebase válido para este proyecto. */
    public Optional<FirebaseIdentity> verificar(String token) {
        if (decoder == null || token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Jwt jwt = decoder.decode(token.trim());
            Boolean verificado = jwt.getClaim("email_verified");
            Instant iat = jwt.getIssuedAt();
            Instant exp = jwt.getExpiresAt();
            return Optional.of(new FirebaseIdentity(
                    jwt.getSubject(),
                    jwt.getClaimAsString("email"),
                    Boolean.TRUE.equals(verificado),
                    jwt.getClaimAsString("name"),
                    iat != null ? iat.getEpochSecond() : 0L,
                    exp != null ? exp.getEpochSecond() : 0L));
        } catch (Exception e) {
            LOG.debug("ID token de Firebase rechazado: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
