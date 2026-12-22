package com.admission.application.dto;

import com.admission.application.domain.ApplicationStatus;
import com.admission.application.entity.AdmissionApplication;

import java.time.Instant;
import java.util.UUID;

public record ApplicationResponse(
        UUID id,
        UUID applicantId,
        UUID programId,
        ApplicationStatus status,
        String note,
        Instant submittedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static ApplicationResponse from(AdmissionApplication application) {
        return new ApplicationResponse(
                application.getId(),
                application.getApplicantId(),
                application.getProgramId(),
                application.getStatus(),
                application.getNote(),
                application.getSubmittedAt(),
                application.getCreatedAt(),
                application.getUpdatedAt()
        );
    }
}
