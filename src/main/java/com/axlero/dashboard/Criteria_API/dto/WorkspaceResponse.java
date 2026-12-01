package com.axlero.dashboard.Criteria_API.dto;

import com.axlero.dashboard.Criteria_API.enums.WorkspaceRole;

/** Contract: openapi WorkspaceResponse. role is the CALLER's role in that workspace. */
public record WorkspaceResponse(Long id, String name, WorkspaceRole role) {
}
