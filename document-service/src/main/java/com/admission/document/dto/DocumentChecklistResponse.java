package com.admission.document.dto;

import com.admission.document.domain.DocumentStatus;
import com.admission.document.entity.DocumentChecklist;

import java.time.Instant;
import java.util.UUID;

public record DocumentChecklistResponse(
        UUID id,
        UUID applicationId,
        UUID applicantId,
        String documentType,
        DocumentStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static DocumentChecklistResponse from(DocumentChecklist entity) {
        return new DocumentChecklistResponse(
                entity.getId(),
                entity.getApplicationId(),
                entity.getApplicantId(),
                entity.getDocumentType(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
