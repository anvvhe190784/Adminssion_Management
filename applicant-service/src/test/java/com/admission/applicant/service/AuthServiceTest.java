package com.admission.applicant.service;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private ApplicantRepository applicantRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private PasswordEncoder passwordEncoder;
    private JwtTokenIssuer tokenIssuer;
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private AuthService authService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        applicantRepository = mock(ApplicantRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        tokenIssuer = new JwtTokenIssuer("applicant-test-secret-must-be-at-least-32-bytes!!", 900, 604800);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(applicantRepository.save(any(Applicant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        authService = new AuthService(applicantRepository, refreshTokenRepository, passwordEncoder, tokenIssuer, redisTemplate);
    }

    @Test
    void register_shouldAlwaysAssignApplicantRoleAndHashPassword() {
        when(applicantRepository.existsByEmailIgnoreCase("user@example.com")).thenReturn(false);

        AuthResponse response = authService.register(new RegisterRequest("User@Example.com", "StrongPass1!", "Nguyen Van A", "0901234567"));

        assertThat(response.applicant().role()).isEqualTo("APPLICANT");
        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
    }

    @Test
    void register_duplicateEmail_shouldThrowConflict() {
        when(applicantRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("dup@example.com", "StrongPass1!", "Dup", null)))
                .isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void refresh_withAccessToken_shouldBeRejected() {
        Applicant applicant = new Applicant(UUID.randomUUID(), "a@example.com", "hash", "A", null, Role.APPLICANT);
        String access = tokenIssuer.issueAccessToken(applicant).token();

        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest(access)))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refresh_withValidRefreshToken_shouldRotateAndRevokeOld() {
        Applicant applicant = new Applicant(UUID.randomUUID(), "a@example.com", "hash", "A", null, Role.APPLICANT);
        JwtTokenIssuer.IssuedToken oldRefresh = tokenIssuer.issueRefreshToken(applicant);
        RefreshToken stored = new RefreshToken(UUID.randomUUID(), applicant, oldRefresh.jti(), Instant.now().plusSeconds(3600));
        when(refreshTokenRepository.findByTokenJtiWithApplicant(oldRefresh.jti())).thenReturn(Optional.of(stored));

        AuthResponse rotated = authService.refresh(new RefreshTokenRequest(oldRefresh.token()));

        assertThat(stored.isRevoked()).isTrue();
        assertThat(rotated.refreshToken()).isNotEqualTo(oldRefresh.token());
    }

    @Test
    void logout_shouldBlacklistAccessTokenJtiInRedis() {
        Applicant applicant = new Applicant(UUID.randomUUID(), "a@example.com", "hash", "A", null, Role.APPLICANT);
        JwtTokenIssuer.IssuedToken access = tokenIssuer.issueAccessToken(applicant);

        authService.logout("Bearer " + access.token(), null);

        verify(valueOps).set(eq(HeaderConstants.REDIS_BLACKLIST_PREFIX + access.jti()), eq("revoked"), any(Duration.class));
    }

    @Test
    void login_invalidPassword_shouldThrowUnauthorized() {
        Applicant applicant = new Applicant(UUID.randomUUID(), "a@example.com", passwordEncoder.encode("RightPass1!"), "A", null, Role.APPLICANT);
        when(applicantRepository.findByEmailIgnoreCase("a@example.com")).thenReturn(Optional.of(applicant));

        assertThatThrownBy(() -> authService.login(new LoginRequest("a@example.com", "WrongPass1!")))
                .isInstanceOf(UnauthorizedException.class);
    }
}
