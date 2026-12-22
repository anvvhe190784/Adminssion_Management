package com.admission.gateway.filter;

import com.admission.common.constants.HeaderConstants;
import com.admission.gateway.config.GatewaySecurityProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SecurityAndCorrelationFilterTest {

    private static final String SECRET = "gateway-test-secret-must-be-at-least-32-bytes-long";
    private SecurityAndCorrelationFilter filter;
    private ReactiveStringRedisTemplate redisTemplate;
    private GatewayFilterChain chain;
    private SecretKey key;

    @BeforeEach
    void setUp() {
        GatewaySecurityProperties props = new GatewaySecurityProperties();
        props.setJwtSecret(SECRET);
        redisTemplate = mock(ReactiveStringRedisTemplate.class);
        chain = mock(GatewayFilterChain.class);
        when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());
        filter = new SecurityAndCorrelationFilter(props, redisTemplate);
        key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    private String issueToken(String type, String jti) {
        return Jwts.builder()
                .id(jti)
                .subject("applicant-42")
                .claim(HeaderConstants.CLAIM_EMAIL, "student@example.com")
                .claim(HeaderConstants.CLAIM_ROLES, List.of("APPLICANT"))
                .claim(HeaderConstants.CLAIM_TOKEN_TYPE, type)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(15, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    @Test
    void publicPath_shouldStripSpoofedIdentityHeadersAndAttachCorrelationId() {
        MockServerHttpRequest req = MockServerHttpRequest.post("/api/v1/auth/login")
                .header(HeaderConstants.USER_ROLES, "ADMIN")
                .header(HeaderConstants.USER_ID, "spoofed-id")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(captor.capture());
        HttpHeaders forwarded = captor.getValue().getRequest().getHeaders();
        assertThat(forwarded.containsKey(HeaderConstants.USER_ROLES)).isFalse();
        assertThat(forwarded.containsKey(HeaderConstants.USER_ID)).isFalse();
        assertThat(forwarded.getFirst(HeaderConstants.CORRELATION_ID)).isNotBlank();
        assertThat(exchange.getResponse().getHeaders().getFirst(HeaderConstants.CORRELATION_ID)).isNotBlank();
    }

    @Test
    void protectedPath_withoutToken_shouldReturn401() {
        MockServerHttpRequest req = MockServerHttpRequest.get("/api/v1/applications/me").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void protectedPath_withRefreshToken_shouldReturn401() {
        String refresh = issueToken(HeaderConstants.TOKEN_TYPE_REFRESH, UUID.randomUUID().toString());
        MockServerHttpRequest req = MockServerHttpRequest.get("/api/v1/applications/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + refresh)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void protectedPath_withBlacklistedToken_shouldReturn401() {
        String jti = UUID.randomUUID().toString();
        String access = issueToken(HeaderConstants.TOKEN_TYPE_ACCESS, jti);
        when(redisTemplate.hasKey(HeaderConstants.REDIS_BLACKLIST_PREFIX + jti)).thenReturn(Mono.just(true));

        MockServerHttpRequest req = MockServerHttpRequest.get("/api/v1/applications/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void protectedPath_withValidAccessToken_shouldForwardTrustedHeaders() {
        String jti = UUID.randomUUID().toString();
        String access = issueToken(HeaderConstants.TOKEN_TYPE_ACCESS, jti);
        when(redisTemplate.hasKey(anyString())).thenReturn(Mono.just(false));

        MockServerHttpRequest req = MockServerHttpRequest.get("/api/v1/applications/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
                .header(HeaderConstants.USER_ROLES, "ADMIN") // spoof attempt
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(captor.capture());
        HttpHeaders forwarded = captor.getValue().getRequest().getHeaders();
        assertThat(forwarded.getFirst(HeaderConstants.USER_ID)).isEqualTo("applicant-42");
        assertThat(forwarded.getFirst(HeaderConstants.USER_EMAIL)).isEqualTo("student@example.com");
        assertThat(forwarded.getFirst(HeaderConstants.USER_ROLES)).isEqualTo("APPLICANT");
        assertThat(forwarded.getFirst(HeaderConstants.CORRELATION_ID)).isNotBlank();
    }
}
