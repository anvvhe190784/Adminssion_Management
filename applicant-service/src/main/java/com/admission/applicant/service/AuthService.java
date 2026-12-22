package com.admission.applicant.service;

import com.admission.applicant.dto.ApplicantResponse;
import com.admission.applicant.dto.AuthResponse;
import com.admission.applicant.dto.LoginRequest;
import com.admission.applicant.dto.RefreshTokenRequest;
import com.admission.applicant.dto.RegisterRequest;
import com.admission.applicant.entity.Applicant;
import com.admission.applicant.entity.RefreshToken;
import com.admission.applicant.entity.Role;
import com.admission.applicant.repository.ApplicantRepository;
import com.admission.applicant.repository.RefreshTokenRepository;
import com.admission.applicant.security.JwtTokenIssuer;
import com.admission.common.constants.HeaderConstants;
import com.admission.common.exception.BusinessConflictException;
import com.admission.common.exception.UnauthorizedException;
import com.admission.common.security.JwtClaims;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class AuthService {

    private final ApplicantRepository applicantRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenIssuer jwtTokenIssuer;
    private final StringRedisTemplate redisTemplate;

    public AuthService(ApplicantRepository applicantRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenIssuer jwtTokenIssuer,
                       StringRedisTemplate redisTemplate) {
        this.applicantRepository = applicantRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenIssuer = jwtTokenIssuer;
        this.redisTemplate = redisTemplate;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase();
        if (applicantRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessConflictException("An account with this email already exists");
        }
        String hash = passwordEncoder.encode(req.password());
        // Always force APPLICANT role on self-registration
        Applicant applicant = new Applicant(
                UUID.randomUUID(), normalizedEmail, hash, req.fullName().trim(), req.phone(), Role.APPLICANT);
        applicantRepository.save(applicant);
        return issueTokenPair(applicant);
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase();
        Applicant applicant = applicantRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        if (!passwordEncoder.matches(req.password(), applicant.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password");
        }
        return issueTokenPair(applicant);
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest req) {
        JwtClaims claims = jwtTokenIssuer.parseAndValidateRefreshToken(req.refreshToken());
        RefreshToken stored = refreshTokenRepository.findByTokenJtiWithApplicant(claims.jti())
                .orElseThrow(() -> new UnauthorizedException("Refresh token not recognized"));
        if (stored.isRevoked() || stored.getExpiresAt().isBefore(Instant.now())) {
            throw new UnauthorizedException("Refresh token is revoked or expired");
        }
        stored.revoke();
        return issueTokenPair(stored.getApplicant());
    }

    /**
     * Revokes the refresh token in PostgreSQL and blacklists the access token JTI in Redis
     * OUTSIDE the database transaction to prevent holding JDBC connections during remote I/O.
     */
    public void logout(String authHeader, String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            revokeRefreshTokenInDb(refreshToken);
        }
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String accessToken = authHeader.substring(7).trim();
            JwtClaims claims = jwtTokenIssuer.parseAndValidateAccessToken(accessToken);
            if (claims.jti() != null && claims.expiresAt() != null) {
                Duration remaining = Duration.between(Instant.now(), claims.expiresAt());
                if (!remaining.isNegative() && !remaining.isZero()) {
                    redisTemplate.opsForValue().set(
                            HeaderConstants.REDIS_BLACKLIST_PREFIX + claims.jti(), "revoked", remaining);
                }
            }
        }
    }

    @Transactional
    protected void revokeRefreshTokenInDb(String rawRefreshToken) {
        JwtClaims claims = jwtTokenIssuer.parseAndValidateRefreshToken(rawRefreshToken);
        refreshTokenRepository.findByTokenJti(claims.jti()).ifPresent(RefreshToken::revoke);
    }

    private AuthResponse issueTokenPair(Applicant applicant) {
        JwtTokenIssuer.IssuedToken access = jwtTokenIssuer.issueAccessToken(applicant);
        JwtTokenIssuer.IssuedToken refresh = jwtTokenIssuer.issueRefreshToken(applicant);
        refreshTokenRepository.save(new RefreshToken(
                UUID.randomUUID(), applicant, refresh.jti(), refresh.expiresAt()));
        return new AuthResponse(
                access.token(), refresh.token(), jwtTokenIssuer.getAccessTtlSeconds(), ApplicantResponse.from(applicant));
    }
}
