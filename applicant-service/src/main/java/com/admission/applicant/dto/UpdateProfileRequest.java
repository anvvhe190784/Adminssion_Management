package com.admission.applicant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank @Size(max = 120) String fullName,
        @Pattern(regexp = "^[0-9+\\-()\\s]{8,20}$", message = "Invalid phone format") String phone
) {
}
