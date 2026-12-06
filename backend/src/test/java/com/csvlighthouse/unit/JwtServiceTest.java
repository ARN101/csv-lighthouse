package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.csvlighthouse.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-0123456789";
    private static final String OTHER_SECRET = "another-secret-another-secret-another-0123456";

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, 24);
    }

    @Test
    void createdTokenParsesBackToUserId() {
        String token = jwtService.createToken(42L, "alice@example.com");

        assertThat(token).isNotBlank();
        assertThat(token.split("\\.")).hasSize(3);
        assertThat(jwtService.parseUserId(token)).contains(42L);
    }

    @Test
    void tokenCarriesSubjectEmailAndExpiry() {
        String token = jwtService.createToken(7L, "bob@example.com");

        Claims claims = Jwts.parser().verifyWith(key(SECRET)).build()
                .parseSignedClaims(token).getPayload();

        assertThat(claims.getSubject()).isEqualTo("7");
        assertThat(claims.get("email", String.class)).isEqualTo("bob@example.com");
        assertThat(claims.getIssuedAt()).isNotNull();
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
        long lifetimeMs = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
        assertThat(lifetimeMs).isEqualTo(24L * 60 * 60 * 1000);
    }

    @Test
    void expiredTokenIsRejected() {
        Instant past = Instant.now().minusSeconds(3600);
        String expired = Jwts.builder()
                .subject("42")
                .claim("email", "alice@example.com")
                .issuedAt(Date.from(past.minusSeconds(60)))
                .expiration(Date.from(past))
                .signWith(key(SECRET), Jwts.SIG.HS256)
                .compact();

        assertThat(jwtService.parseUserId(expired)).isEmpty();
    }

    @Test
    void tamperedPayloadIsRejected() {
        String token = jwtService.createToken(42L, "alice@example.com");
        String[] parts = token.split("\\.");
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"1\",\"email\":\"admin@example.com\"}".getBytes(StandardCharsets.UTF_8));
        String tampered = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThat(jwtService.parseUserId(tampered)).isEmpty();
    }

    @Test
    void tamperedSignatureIsRejected() {
        String token = jwtService.createToken(42L, "alice@example.com");
        char last = token.charAt(token.length() - 1);
        String tampered = token.substring(0, token.length() - 1) + (last == 'A' ? 'B' : 'A');

        assertThat(jwtService.parseUserId(tampered)).isEmpty();
    }

    @Test
    void tokenSignedWithDifferentSecretIsRejected() {
        String foreign = new JwtService(OTHER_SECRET, 24).createToken(42L, "alice@example.com");

        assertThat(jwtService.parseUserId(foreign)).isEmpty();
    }

    @Test
    void unsignedTokenIsRejected() {
        String unsigned = Jwts.builder().subject("42").compact();

        assertThat(jwtService.parseUserId(unsigned)).isEmpty();
    }

    @Test
    void garbageAndEmptyTokensAreRejected() {
        assertThat(jwtService.parseUserId("not-a-jwt")).isEmpty();
        assertThat(jwtService.parseUserId("a.b.c")).isEmpty();
        assertThat(jwtService.parseUserId("")).isEmpty();
    }

    @Test
    void nonNumericSubjectIsRejected() {
        String token = Jwts.builder()
                .subject("not-a-number")
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(key(SECRET), Jwts.SIG.HS256)
                .compact();

        assertThat(jwtService.parseUserId(token)).isEmpty();
    }

    @Test
    void shortSecretIsRejectedAtStartup() {
        assertThatThrownBy(() -> new JwtService("too-short-secret", 24))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void secretOfExactly32BytesIsAccepted() {
        String exactly32 = "0123456789abcdef0123456789abcdef";
        assertThat(exactly32.getBytes(StandardCharsets.UTF_8)).hasSize(32);

        JwtService service = new JwtService(exactly32, 1);

        assertThat(service.parseUserId(service.createToken(5L, "c@example.com"))).contains(5L);
    }

    private static SecretKey key(String secret) {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
}
