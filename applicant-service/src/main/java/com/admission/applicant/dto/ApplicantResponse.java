package com.admission.applicant.dto;

import com.admission.applicant.entity.Applicant;

import java.time.Instant;
import java.util.UUID;

public record ApplicantResponse(
        UUID id,
        String email,
        String fullName,
        String phone,
        String role,
        Instant createdAt
) {
    public static ApplicantResponse from(Applicant applicant) {
        return new ApplicantResponse(
                applicant.getId(),
                applicant.getEmail(),
                applicant.getFullName(),
                applicant.getPhone(),
                applicant.getRole().name(),
                applicant.getCreatedAt()
        );
    }
}
