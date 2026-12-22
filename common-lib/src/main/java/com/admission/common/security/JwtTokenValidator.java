package com.admission.common.security;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.exception.UnauthorizedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

/**
 * Stateless HMAC-SHA256 JWT validator enforcing strict ACCESS vs REFRESH token separation.
 */
public class JwtTokenValidator {

    private static final int MIN_SECRET_BYTES = 32;
    private final SecretKey signingKey;

    public JwtTokenValidator(String rawSecret) {
        if (rawSecret == null || rawSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("JWT secret must be at least 32 bytes long");
        }
        this.signingKey = Keys.hmacShaKeyFor(rawSecret.getBytes(StandardCharsets.UTF_8));
    }

    public JwtClaims parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            throw new UnauthorizedException("Missing authentication token");
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String subject = claims.getSubject();
            String email = claims.get(HeaderConstants.CLAIM_EMAIL, String.class);
            String tokenType = claims.get(HeaderConstants.CLAIM_TOKEN_TYPE, String.class);
            String jti = claims.getId();
            Instant expiresAt = claims.getExpiration() != null ? claims.getExpiration().toInstant() : null;

            List<String> roles = extractRoles(claims.get(HeaderConstants.CLAIM_ROLES));
            return new JwtClaims(subject, email, roles, tokenType, jti, expiresAt);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new UnauthorizedException("Invalid or expired authentication token");
        }
    }

    /**
     * Strictly accepts only ACCESS tokens; rejects REFRESH tokens on resource endpoints.
     */
    public JwtClaims validateAccessToken(String token) {
        JwtClaims parsed = parseAndValidate(token);
        if (!HeaderConstants.TOKEN_TYPE_ACCESS.equals(parsed.tokenType())) {
            throw new UnauthorizedException("Invalid token type: ACCESS token required");
        }
        if (parsed.userId() == null || parsed.userId().isBlank()) {
            throw new UnauthorizedException("Token subject is missing");
        }
        return parsed;
    }

    private List<String> extractRoles(Object rawRoles) {
        if (rawRoles instanceof List<?> list) {
            return list.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .toList();
        }
        return Collections.emptyList();
    }
}
