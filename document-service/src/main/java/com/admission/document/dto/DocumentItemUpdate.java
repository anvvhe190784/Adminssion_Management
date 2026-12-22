package com.admission.document.dto;

import com.admission.document.domain.DocumentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record DocumentItemUpdate(
        @NotBlank(message = "Document type is required")
        String documentType,
        @NotNull(message = "Document status is required")
        DocumentStatus status
) {
}
