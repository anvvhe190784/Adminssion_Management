package com.admission.applicant.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Intentionally excludes role field so clients can NEVER self-register as ADMIN or REVIEWER.
 */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 180) String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 120) String fullName,
        @Pattern(regexp = "^[0-9+\\-()\\s]{8,20}$", message = "Invalid phone format") String phone
) {
}
