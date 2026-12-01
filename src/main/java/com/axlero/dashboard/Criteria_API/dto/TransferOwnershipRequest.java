package com.axlero.dashboard.Criteria_API.dto;

import jakarta.validation.constraints.NotNull;

/** Contract: openapi TransferOwnershipRequest. */
public record TransferOwnershipRequest(@NotNull(message = "newAdminUserId is required") Long newAdminUserId) {
}
