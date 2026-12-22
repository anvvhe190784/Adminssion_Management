package com.admission.review.dto;

import com.admission.review.domain.ReviewStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewDecisionRequest(
        @NotNull(message = "Decision is required")
        ReviewStatus decision,

        @Min(value = 0, message = "Score must be at least 0")
        @Max(value = 100, message = "Score must be at most 100")
        Integer score,

        @Size(max = 1000, message = "Reason must not exceed 1000 characters")
        String reason
) {
}
