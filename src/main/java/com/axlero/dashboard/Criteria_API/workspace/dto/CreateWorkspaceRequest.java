package com.axlero.dashboard.Criteria_API.workspace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Contract: openapi CreateWorkspaceRequest. */
public record CreateWorkspaceRequest(
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must be at most 100 characters")
        String name) {

    public CreateWorkspaceRequest {
        name = name == null ? null : name.trim();
    }
}
