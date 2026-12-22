package com.admission.program.dto;

import com.admission.program.entity.Program;

import java.time.Instant;
import java.util.UUID;

public record ProgramResponse(
        UUID id,
        String code,
        String name,
        String description,
        int quota,
        int enrolledCount,
        int remainingQuota,
        String status,
        Instant updatedAt
) {
    public static ProgramResponse from(Program p) {
        return new ProgramResponse(
                p.getId(),
                p.getCode(),
                p.getName(),
                p.getDescription(),
                p.getQuota(),
                p.getEnrolledCount(),
                Math.max(0, p.getQuota() - p.getEnrolledCount()),
                p.getStatus().name(),
                p.getUpdatedAt()
        );
    }
}
