package com.admission.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateApplicationRequest(
        @NotNull(message = "programId is required")
        UUID programId,

        @Size(max = 1000, message = "note must not exceed 1000 characters")
        String note
) {
}
