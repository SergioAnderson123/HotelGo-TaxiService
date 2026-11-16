package com.hotelgo.taxiservice.auth;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Verifica que solo se acepten ID tokens de Firebase bien firmados, del proyecto correcto y vigentes. */
class FirebaseTokenServiceTest {

    private static final String PROJECT = "hotelgo-89e15";
    private static KeyPair claves;
    private static KeyPair clavesAjenas;
    private static FirebaseTokenService servicio;

    @BeforeAll
    static void preparar() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        claves = gen.generateKeyPair();
        clavesAjenas = gen.generateKeyPair();
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) claves.getPublic()).build();
        decoder.setJwtValidator(FirebaseTokenService.validadores(PROJECT));
        servicio = new FirebaseTokenService(decoder);
    }

    private static String token(KeyPair firmante, String issuer, String audience, long expiraEnMs) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject("uid-123")
                .issueTime(new Date(System.currentTimeMillis() - 60_000))
                .expirationTime(new Date(System.currentTimeMillis() + expiraEnMs))
                .claim("email", "huesped@correo.com")
                .claim("email_verified", true)
                .claim("name", "Huésped Prueba")
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner((RSAPrivateKey) firmante.getPrivate()));
        return jwt.serialize();
    }

    @Test
    void aceptaTokenValido() throws Exception {
        Optional<FirebaseTokenService.FirebaseIdentity> id = servicio.verificar(
                token(claves, "https://securetoken.google.com/" + PROJECT, PROJECT, 3_600_000));
        assertTrue(id.isPresent());
        assertEquals("uid-123", id.get().uid());
        assertEquals("huesped@correo.com", id.get().email());
        assertTrue(id.get().emailVerified());
    }

    @Test
    void rechazaEmisorDeOtroProyecto() throws Exception {
        assertTrue(servicio.verificar(
                token(claves, "https://securetoken.google.com/otro-proyecto", PROJECT, 3_600_000)).isEmpty());
    }

    @Test
    void rechazaAudienceDeOtroProyecto() throws Exception {
        assertTrue(servicio.verificar(
                token(claves, "https://securetoken.google.com/" + PROJECT, "otro-proyecto", 3_600_000)).isEmpty());
    }

    @Test
    void rechazaTokenVencido() throws Exception {
        assertTrue(servicio.verificar(
                token(claves, "https://securetoken.google.com/" + PROJECT, PROJECT, -3_600_000)).isEmpty());
    }

    @Test
    void rechazaFirmaDeOtraClave() throws Exception {
        assertTrue(servicio.verificar(
                token(clavesAjenas, "https://securetoken.google.com/" + PROJECT, PROJECT, 3_600_000)).isEmpty());
    }

    @Test
    void rechazaBasuraYVacios() {
        assertTrue(servicio.verificar("no.es.un-jwt").isEmpty());
        assertTrue(servicio.verificar("").isEmpty());
        assertTrue(servicio.verificar(null).isEmpty());
    }

    @Test
    void sinProjectIdQuedaDesactivado() {
        FirebaseTokenService apagado = new FirebaseTokenService("", FirebaseTokenService.DEFAULT_JWK_URI);
        assertFalse(apagado.habilitado());
        assertTrue(apagado.verificar("cualquier.token.aqui").isEmpty());
    }
}
