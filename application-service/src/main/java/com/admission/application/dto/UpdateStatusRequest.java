package com.admission.application.dto;

import com.admission.application.domain.ApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateStatusRequest(
        @NotNull(message = "status is required")
        ApplicationStatus status,

        @Size(max = 1000, message = "note must not exceed 1000 characters")
        String note
) {
}
