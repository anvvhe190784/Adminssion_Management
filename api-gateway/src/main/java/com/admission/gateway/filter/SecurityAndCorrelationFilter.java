package com.admission.gateway.filter;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.exception.UnauthorizedException;
import com.admission.common.security.JwtClaims;
import com.admission.common.security.JwtTokenValidator;
import com.admission.gateway.config.GatewaySecurityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Edge security filter:
 * 1. Always strips untrusted inbound X-User-* headers (prevents spoofing).
 * 2. Propagates or generates X-Correlation-Id.
 * 3. Validates JWT ACCESS tokens and checks Redis blacklist on protected routes.
 * 4. Attaches standard security response headers.
 */
@Component
public class SecurityAndCorrelationFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(SecurityAndCorrelationFilter.class);
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private final JwtTokenValidator jwtValidator;
    private final GatewaySecurityProperties securityProperties;
    private final ReactiveStringRedisTemplate redisTemplate;

    public SecurityAndCorrelationFilter(GatewaySecurityProperties securityProperties,
                                        ReactiveStringRedisTemplate redisTemplate) {
        this.securityProperties = securityProperties;
        this.jwtValidator = new JwtTokenValidator(securityProperties.getJwtSecret());
        this.redisTemplate = redisTemplate;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String incomingCorrId = request.getHeaders().getFirst(HeaderConstants.CORRELATION_ID);
        String correlationId = (incomingCorrId != null && !incomingCorrId.isBlank())
                ? incomingCorrId
                : UUID.randomUUID().toString();

        // Always strip untrusted client-supplied identity headers
        ServerHttpRequest.Builder sanitizedBuilder = request.mutate()
                .headers(headers -> {
                    headers.remove(HeaderConstants.USER_ID);
                    headers.remove(HeaderConstants.USER_EMAIL);
                    headers.remove(HeaderConstants.USER_ROLES);
                    headers.set(HeaderConstants.CORRELATION_ID, correlationId);
                });

        ServerHttpResponse response = exchange.getResponse();
        response.getHeaders().set(HeaderConstants.CORRELATION_ID, correlationId);
        addSecurityHeaders(response);

        String path = request.getURI().getPath();
        HttpMethod method = request.getMethod();

        if (HttpMethod.OPTIONS.equals(method) || isPublicPath(path, method)) {
            return chain.filter(exchange.mutate().request(sanitizedBuilder.build()).build());
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return writeUnauthorized(exchange, correlationId, "Missing or malformed Authorization header");
        }

        String token = authHeader.substring(7).trim();
        JwtClaims claims;
        try {
            claims = jwtValidator.validateAccessToken(token);
        } catch (UnauthorizedException ex) {
            return writeUnauthorized(exchange, correlationId, ex.getMessage());
        }

        String blacklistKey = HeaderConstants.REDIS_BLACKLIST_PREFIX + (claims.jti() != null ? claims.jti() : token);
        return redisTemplate.hasKey(blacklistKey)
                .defaultIfEmpty(false)
                .flatMap(isRevoked -> {
                    if (Boolean.TRUE.equals(isRevoked)) {
                        log.warn("revoked_token_rejected userId={} correlationId={}", claims.userId(), correlationId);
                        return writeUnauthorized(exchange, correlationId, "Token has been revoked");
                    }
                    ServerHttpRequest trustedRequest = sanitizedBuilder
                            .header(HeaderConstants.USER_ID, claims.userId())
                            .header(HeaderConstants.USER_EMAIL, claims.email() != null ? claims.email() : "")
                            .header(HeaderConstants.USER_ROLES, String.join(",", claims.roles()))
                            .build();
                    return chain.filter(exchange.mutate().request(trustedRequest).build());
                })
                .onErrorResume(ex -> {
                    log.error("redis_blacklist_check_failed correlationId={}", correlationId, ex);
                    return writeError(exchange, HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable",
                            "Authentication verification temporarily unavailable", correlationId);
                });
    }

    private boolean isPublicPath(String path, HttpMethod method) {
        if (HttpMethod.GET.equals(method) && PATH_MATCHER.match("/api/v1/programs/**", path)) {
            return true;
        }
        for (String pattern : securityProperties.getPublicPaths()) {
            if (PATH_MATCHER.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    private void addSecurityHeaders(ServerHttpResponse response) {
        HttpHeaders headers = response.getHeaders();
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "no-referrer");
    }

    private Mono<Void> writeUnauthorized(ServerWebExchange exchange, String correlationId, String detail) {
        return writeError(exchange, HttpStatus.UNAUTHORIZED, "Unauthorized", detail, correlationId);
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String title,
                                  String detail, String correlationId) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        String body = String.format(
                "{\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\",\"correlationId\":\"%s\",\"timestamp\":\"%s\"}",
                title, status.value(), detail.replace("\"", "'"), correlationId, Instant.now());
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }
}
