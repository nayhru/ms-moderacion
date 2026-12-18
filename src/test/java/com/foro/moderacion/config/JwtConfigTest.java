package com.foro.moderacion.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtConfigTest {

    // Claves ficticias, solo para estas pruebas
    private static final String SECRETO = "clave-ficticia-solo-para-pruebas-unitarias-0123456789";
    private static final String OTRO_SECRETO = "otra-clave-ficticia-que-no-corresponde-0123456789";

    private final JwtDecoder decodificador = new JwtConfig().jwtDecoder(SECRETO);

    private static String firmar(String secreto, Instant expira) {
        NimbusJwtEncoder codificador = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        JwtClaimsSet datos = JwtClaimsSet.builder()
                .subject("moderador")
                .claim("uid", 2L)
                .claim("rol", "MODERADOR")
                .issuedAt(expira.minus(2, ChronoUnit.HOURS))
                .expiresAt(expira)
                .build();
        return codificador.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), datos))
                .getTokenValue();
    }

    @Test
    @DisplayName("Un token firmado con la clave compartida se valida y conserva sus claims")
    void tokenValidoSeDecodifica() {
        Jwt jwt = decodificador.decode(firmar(SECRETO, Instant.now().plus(1, ChronoUnit.HOURS)));

        assertEquals("moderador", jwt.getSubject());
        assertEquals("MODERADOR", jwt.getClaimAsString("rol"));
        assertEquals(2L, ((Number) jwt.getClaim("uid")).longValue());
    }

    @Test
    @DisplayName("Un token firmado con otra clave es rechazado")
    void tokenConOtraClaveEsRechazado() {
        String token = firmar(OTRO_SECRETO, Instant.now().plus(1, ChronoUnit.HOURS));

        assertThrows(JwtException.class, () -> decodificador.decode(token));
    }

    @Test
    @DisplayName("Un token vencido es rechazado")
    void tokenVencidoEsRechazado() {
        String token = firmar(SECRETO, Instant.now().minus(1, ChronoUnit.HOURS));

        assertThrows(JwtException.class, () -> decodificador.decode(token));
    }
}
