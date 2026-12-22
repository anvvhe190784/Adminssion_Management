package com.admission.common.security;

import com.admission.common.constants.HeaderConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Reads trusted identity headers populated by API Gateway and populates Spring SecurityContext.
 * Intentionally NOT annotated with @Component so each service registers it explicitly in SecurityConfig.
 */
public class GatewayAuthenticationFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String rawUserId = request.getHeader(HeaderConstants.USER_ID);
        if (rawUserId != null && !rawUserId.isBlank()) {
            try {
                UUID userId = UUID.fromString(rawUserId.trim());
                String email = request.getHeader(HeaderConstants.USER_EMAIL);
                String rawRoles = request.getHeader(HeaderConstants.USER_ROLES);

                Set<String> roles = (rawRoles == null || rawRoles.isBlank())
                        ? Set.of()
                        : Arrays.stream(rawRoles.split(","))
                                .map(String::trim)
                                .filter(s -> !s.isEmpty())
                                .collect(Collectors.toUnmodifiableSet());

                var authorities = roles.stream()
                        .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                        .toList();

                CurrentUser currentUser = new CurrentUser(userId, email != null ? email : "", roles);
                var authentication = new UsernamePasswordAuthenticationToken(currentUser, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (IllegalArgumentException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
