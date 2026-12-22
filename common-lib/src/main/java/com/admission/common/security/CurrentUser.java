package com.admission.common.security;

import com.admission.common.exception.ForbiddenAccessException;

import java.util.Set;
import java.util.UUID;

/**
 * Authenticated caller identity injected from trusted API Gateway headers.
 * Provides reusable BOLA/IDOR ownership guards for downstream services.
 */
public record CurrentUser(UUID userId, String email, Set<String> roles) {

    public boolean hasRole(String role) {
        return roles != null && roles.contains(role);
    }

    public boolean isStaff() {
        return hasRole("ADMIN") || hasRole("REVIEWER");
    }

    public void requireOwnerOrStaff(UUID resourceOwnerId) {
        if (isStaff()) {
            return;
        }
        if (userId == null || !userId.equals(resourceOwnerId)) {
            throw new ForbiddenAccessException("You do not have permission to access this resource");
        }
    }
}
