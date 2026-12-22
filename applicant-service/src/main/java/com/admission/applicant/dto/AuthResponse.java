package com.admission.applicant.dto;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        long expiresInSeconds,
        ApplicantResponse applicant
) {
}
