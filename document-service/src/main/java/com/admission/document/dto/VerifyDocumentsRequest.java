package com.admission.document.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record VerifyDocumentsRequest(
        @NotEmpty(message = "At least one document update is required")
        List<@Valid DocumentItemUpdate> items
) {
}
