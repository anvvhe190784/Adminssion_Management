package com.admission.common.security;

import java.time.Instant;
import java.util.List;

public record JwtClaims(
        String userId,
        String email,
        List<String> roles,
        String tokenType,
        String jti,
        Instant expiresAt
) {
}
