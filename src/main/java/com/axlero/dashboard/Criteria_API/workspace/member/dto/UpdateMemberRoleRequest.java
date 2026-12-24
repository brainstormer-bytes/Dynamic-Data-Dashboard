package com.axlero.dashboard.Criteria_API.workspace.member.dto;

import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import jakarta.validation.constraints.NotNull;

/** Contract: openapi UpdateMemberRoleRequest. role must be EDITOR or VIEWER (checked in MemberService); never ADMIN. */
public record UpdateMemberRoleRequest(@NotNull(message = "role is required") WorkspaceRole role) {
}
