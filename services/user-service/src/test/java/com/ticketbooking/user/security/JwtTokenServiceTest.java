package com.ticketbooking.user.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class JwtTokenServiceTest {

    private static final String SECRET = "test-only-secret-must-be-32-bytes-min";
    private static final String ISSUER = "ticket-booking/user-service";

    private final JwtTokenService tokenService = new JwtTokenService(
            new JwtProperties(SECRET, Duration.ofMinutes(15), ISSUER),
            encoder());

    @Test
    void tokenCarriesSubjectEmailRolesIssuerAndExpiry() {
        UUID userId = UUID.fromString("6f1b5c2e-3a7d-4e18-9c44-2b8a1d0e5f77");
        Instant before = Instant.now();

        String token = tokenService.createAccessToken(userId, "ada@example.com", "USER");
        Jwt jwt = decoder().decode(token);

        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("ada@example.com");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("USER");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(ISSUER);
        assertThat(jwt.getExpiresAt()).isAfter(before.plus(Duration.ofMinutes(14)));
        assertThat(jwt.getExpiresAt()).isBefore(Instant.now().plus(Duration.ofMinutes(16)));
        assertThat(tokenService.expiresInSeconds()).isEqualTo(900);
    }

    private static JwtEncoder encoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey()));
    }

    private static JwtDecoder decoder() {
        return NimbusJwtDecoder.withSecretKey(secretKey()).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private static SecretKey secretKey() {
        return new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
