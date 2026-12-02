package com.axlero.dashboard.Criteria_API.authentication.dto;

import com.axlero.dashboard.Criteria_API.authentication.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Contract: openapi ResetPasswordRequest (POST /auth/reset-password). toString is overridden because a record would
 * otherwise print the token and the new password into any log line that formats the request.
 */
public record ResetPasswordRequest(
        @NotBlank(message = "token is required")
        @Size(max = 256, message = "token is too long")
        String token,
        @NotBlank(message = "newPassword is required")
        @StrongPassword
        String newPassword) {

    public ResetPasswordRequest {
        token = token == null ? null : token.trim();
    }

    @Override
    public String toString() {
        return "ResetPasswordRequest[token=<redacted>, newPassword=<redacted>]";
    }
}
