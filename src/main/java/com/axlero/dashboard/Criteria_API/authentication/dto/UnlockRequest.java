package com.axlero.dashboard.Criteria_API.authentication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/** Contract: openapi UnlockRequest (POST /auth/unlock). */
public record UnlockRequest(
        @NotBlank(message = "email is required")
        @Size(max = 254, message = "email must be at most 254 characters")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$", message = "email must be a valid address")
        String email) {

    public UnlockRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
