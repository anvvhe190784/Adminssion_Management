package com.admission.applicant.security;

import com.admission.applicant.entity.Applicant;
import com.admission.common.constants.HeaderConstants;
import com.admission.common.exception.UnauthorizedException;
import com.admission.common.security.JwtClaims;
import com.admission.common.security.JwtTokenValidator;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Component
public class JwtTokenIssuer {

    private final SecretKey signingKey;
    private final JwtTokenValidator validator;
    private final long accessTtlSeconds;
    private final long refreshTtlSeconds;

    public JwtTokenIssuer(@Value("${jwt.secret}") String secret,
                          @Value("${jwt.access-ttl-seconds:900}") long accessTtlSeconds,
                          @Value("${jwt.refresh-ttl-seconds:604800}") long refreshTtlSeconds) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("jwt.secret must be at least 32 bytes long");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.validator = new JwtTokenValidator(secret);
        this.accessTtlSeconds = accessTtlSeconds;
        this.refreshTtlSeconds = refreshTtlSeconds;
    }

    public IssuedToken issueAccessToken(Applicant applicant) {
        String jti = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(accessTtlSeconds);
        String token = Jwts.builder()
                .id(jti)
                .subject(applicant.getId().toString())
                .claim(HeaderConstants.CLAIM_EMAIL, applicant.getEmail())
                .claim(HeaderConstants.CLAIM_ROLES, List.of(applicant.getRole().name()))
                .claim(HeaderConstants.CLAIM_TOKEN_TYPE, HeaderConstants.TOKEN_TYPE_ACCESS)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();
        return new IssuedToken(token, jti, expiry);
    }

    public IssuedToken issueRefreshToken(Applicant applicant) {
        String jti = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(refreshTtlSeconds);
        String token = Jwts.builder()
                .id(jti)
                .subject(applicant.getId().toString())
                .claim(HeaderConstants.CLAIM_EMAIL, applicant.getEmail())
                .claim(HeaderConstants.CLAIM_TOKEN_TYPE, HeaderConstants.TOKEN_TYPE_REFRESH)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();
        return new IssuedToken(token, jti, expiry);
    }

    public JwtClaims parseAndValidateRefreshToken(String token) {
        JwtClaims claims = validator.parseAndValidate(token);
        if (!HeaderConstants.TOKEN_TYPE_REFRESH.equals(claims.tokenType())) {
            throw new UnauthorizedException("Invalid token type: REFRESH token required");
        }
        return claims;
    }

    public JwtClaims parseAndValidateAccessToken(String token) {
        return validator.validateAccessToken(token);
    }

    public long getAccessTtlSeconds() {
        return accessTtlSeconds;
    }

    public record IssuedToken(String token, String jti, Instant expiresAt) {
    }
}
