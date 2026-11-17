package com.hotelgo.taxiservice.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Servicio para generación y validación de JSON Web Tokens (JWT - RFC 7519)
 * firmados con HMAC-SHA256 (HS256) para autenticar a la app móvil mediante
 * el header {@code Authorization: Bearer <token>}.
 */
@Service
public class JwtService {

    private static final String HMAC_ALGO = "HmacSHA256";
    private static final String HEADER_JSON = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final String HEADER_B64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(HEADER_JSON.getBytes(StandardCharsets.UTF_8));

    private final byte[] secretBytes;
    private final long expirationSeconds;

    public record JwtClaims(
            String correo,
            Long usuarioId,
            Rol rol,
            Long taxistaId,
            String nombres,
            long iat,
            long exp,
            /** UID de Firebase cuando el token proviene de Firebase Authentication; null en tokens propios. */
            String firebaseUid,
            /** ID del hotel asociado cuando el usuario tiene rol ADMIN_HOTEL; null en otro caso. */
            Long hotelId
    ) {
        public JwtClaims(String correo, Long usuarioId, Rol rol, Long taxistaId, String nombres, long iat, long exp) {
            this(correo, usuarioId, rol, taxistaId, nombres, iat, exp, null, null);
        }

        public JwtClaims(String correo, Long usuarioId, Rol rol, Long taxistaId, String nombres, long iat, long exp, String firebaseUid) {
            this(correo, usuarioId, rol, taxistaId, nombres, iat, exp, firebaseUid, null);
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger(JwtService.class);
    private static final int MIN_SECRET_LENGTH = 32;

    /**
     * El secreto se lee de la variable de entorno {@code JWT_SECRET}; nunca va en el código.
     * Si falta o es demasiado corto se genera uno aleatorio: es seguro, pero los tokens
     * emitidos dejan de ser válidos cada vez que la app se reinicia.
     */
    public JwtService(
            @Value("${hotelgo.jwt.secret:}") String secret,
            @Value("${hotelgo.jwt.expiration-seconds:86400}") long expirationSeconds) {
        if (secret == null || secret.trim().length() < MIN_SECRET_LENGTH) {
            byte[] random = new byte[48];
            new SecureRandom().nextBytes(random);
            this.secretBytes = random;
            LOG.warn("JWT_SECRET no esta definido (o tiene menos de {} caracteres): se genero un secreto "
                    + "aleatorio temporal. Define JWT_SECRET en produccion.", MIN_SECRET_LENGTH);
        } else {
            this.secretBytes = secret.trim().getBytes(StandardCharsets.UTF_8);
        }
        this.expirationSeconds = expirationSeconds;
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }

    /**
     * Genera un token JWT firmado para el usuario autenticado (Taxista o Superadmin).
     */
    public String generarToken(Usuario usuario) {
        long now = Instant.now().getEpochSecond();
        long exp = now + expirationSeconds;

        StringBuilder payload = new StringBuilder("{");
        payload.append("\"sub\":\"").append(escapeJson(usuario.getCorreo())).append("\",");
        payload.append("\"usuarioId\":").append(usuario.getId()).append(",");
        payload.append("\"rol\":\"").append(usuario.getRol().name()).append("\",");
        if (usuario.getTaxistaId() != null) {
            payload.append("\"taxistaId\":").append(usuario.getTaxistaId()).append(",");
        } else {
            payload.append("\"taxistaId\":null,");
        }
        if (usuario.getHotelId() != null) {
            payload.append("\"hotelId\":").append(usuario.getHotelId()).append(",");
        } else {
            payload.append("\"hotelId\":null,");
        }
        payload.append("\"nombres\":\"").append(escapeJson(usuario.getNombres())).append("\",");
        payload.append("\"iat\":").append(now).append(",");
        payload.append("\"exp\":").append(exp);
        payload.append("}");

        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.toString().getBytes(StandardCharsets.UTF_8));

        String signingInput = HEADER_B64 + "." + payloadB64;
        String signatureB64 = firmar(signingInput);

        return signingInput + "." + signatureB64;
    }

    /**
     * Valida la firma y fecha de expiración de un token JWT.
     * Devuelve {@link Optional#empty()} si el token es inválido, fue alterado o expiró.
     */
    public Optional<JwtClaims> validarToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }

        try {
            String signingInput = parts[0] + "." + parts[1];
            String expectedSig = firmar(signingInput);

            if (!MessageDigest.isEqual(
                    expectedSig.getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8))) {
                return Optional.empty();
            }

            String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);

            Long exp = extractLong(payloadJson, "exp");
            Long iat = extractLong(payloadJson, "iat");
            if (exp == null || Instant.now().getEpochSecond() >= exp) {
                return Optional.empty();
            }

            String correo = extractString(payloadJson, "sub");
            Long usuarioId = extractLong(payloadJson, "usuarioId");
            String rolStr = extractString(payloadJson, "rol");
            Long taxistaId = extractLong(payloadJson, "taxistaId");
            Long hotelId = extractLong(payloadJson, "hotelId");
            String nombres = extractString(payloadJson, "nombres");

            if (correo == null || usuarioId == null || rolStr == null) {
                return Optional.empty();
            }

            Rol rol = Rol.valueOf(rolStr);
            return Optional.of(new JwtClaims(
                    correo,
                    usuarioId,
                    rol,
                    taxistaId,
                    nombres,
                    iat != null ? iat : 0L,
                    exp,
                    null,
                    hotelId
            ));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private String firmar(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALGO));
            byte[] rawHmac = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(rawHmac);
        } catch (Exception e) {
            throw new IllegalStateException("Error al firmar el token JWT", e);
        }
    }

    private static String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String extractString(String json, String key) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
        Matcher m = p.matcher(json);
        if (m.find()) {
            return m.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
        }
        return null;
    }

    private static Long extractLong(String json, String key) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)");
        Matcher m = p.matcher(json);
        if (m.find()) {
            return Long.parseLong(m.group(1));
        }
        return null;
    }
}
