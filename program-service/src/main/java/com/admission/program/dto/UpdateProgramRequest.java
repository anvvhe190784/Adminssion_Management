package com.admission.program.dto;

import com.admission.program.entity.ProgramStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateProgramRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @Min(0) int quota,
        @NotNull ProgramStatus status
) {
}
