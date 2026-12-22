package com.admission.common.security;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.exception.UnauthorizedException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenValidatorTest {

    private static final String SECRET = "test-secret-key-must-be-at-least-32-bytes-long!!";
    private JwtTokenValidator validator;
    private SecretKey key;

    @BeforeEach
    void setUp() {
        validator = new JwtTokenValidator(SECRET);
        key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    private String buildToken(String type, Instant expiry, SecretKey signingKey) {
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject("user-123")
                .claim(HeaderConstants.CLAIM_EMAIL, "applicant@example.com")
                .claim(HeaderConstants.CLAIM_ROLES, List.of("APPLICANT"))
                .claim(HeaderConstants.CLAIM_TOKEN_TYPE, type)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();
    }

    @Test
    void validateAccessToken_shouldSucceedForValidAccessToken() {
        String token = buildToken(HeaderConstants.TOKEN_TYPE_ACCESS, Instant.now().plus(15, ChronoUnit.MINUTES), key);

        JwtClaims claims = validator.validateAccessToken(token);

        assertThat(claims.userId()).isEqualTo("user-123");
        assertThat(claims.email()).isEqualTo("applicant@example.com");
        assertThat(claims.roles()).containsExactly("APPLICANT");
        assertThat(claims.tokenType()).isEqualTo(HeaderConstants.TOKEN_TYPE_ACCESS);
        assertThat(claims.jti()).isNotBlank();
    }

    @Test
    void validateAccessToken_shouldRejectRefreshToken() {
        String refreshToken = buildToken(HeaderConstants.TOKEN_TYPE_REFRESH, Instant.now().plus(7, ChronoUnit.DAYS), key);

        assertThatThrownBy(() -> validator.validateAccessToken(refreshToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("ACCESS token required");
    }

    @Test
    void validateAccessToken_shouldRejectExpiredToken() {
        String expired = buildToken(HeaderConstants.TOKEN_TYPE_ACCESS, Instant.now().minus(5, ChronoUnit.MINUTES), key);

        assertThatThrownBy(() -> validator.validateAccessToken(expired))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void validateAccessToken_shouldRejectTamperedSignature() {
        SecretKey otherKey = Keys.hmacShaKeyFor("another-secret-key-that-is-also-32-bytes-long!!".getBytes(StandardCharsets.UTF_8));
        String tampered = buildToken(HeaderConstants.TOKEN_TYPE_ACCESS, Instant.now().plus(15, ChronoUnit.MINUTES), otherKey);

        assertThatThrownBy(() -> validator.validateAccessToken(tampered))
                .isInstanceOf(UnauthorizedException.class);
    }
}
