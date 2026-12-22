package com.admission.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "gateway.security")
public class GatewaySecurityProperties {

    private String jwtSecret = "change_me_to_a_secure_random_secret_at_least_32_bytes_long";
    private List<String> publicPaths = List.of(
            "/api/v1/auth/**",
            "/actuator/health",
            "/actuator/health/**",
            "/actuator/prometheus",
            "/fallback/**"
    );

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public List<String> getPublicPaths() {
        return publicPaths;
    }

    public void setPublicPaths(List<String> publicPaths) {
        this.publicPaths = publicPaths;
    }
}
