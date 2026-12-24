package com.axlero.dashboard.Criteria_API.workspace.dto;

import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;

/** Contract: openapi WorkspaceResponse. role is the CALLER's role in that workspace. */
public record WorkspaceResponse(Long id, String name, WorkspaceRole role) {
}
