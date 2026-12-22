package com.admission.program.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateProgramRequest(
        @NotBlank @Size(max = 32) String code,
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @Min(0) int quota
) {
}
