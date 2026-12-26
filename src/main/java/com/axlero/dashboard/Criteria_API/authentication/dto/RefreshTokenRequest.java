package com.axlero.dashboard.Criteria_API.authentication.dto;

import jakarta.validation.constraints.NotBlank;

public record RefreshTokenRequest(@NotBlank(message = "refreshToken is required") String refreshToken) {
}