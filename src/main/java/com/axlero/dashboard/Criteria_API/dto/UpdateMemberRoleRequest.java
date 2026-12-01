package com.axlero.dashboard.Criteria_API.dto;

import com.axlero.dashboard.Criteria_API.enums.WorkspaceRole;
import jakarta.validation.constraints.NotNull;

/** Contract: openapi UpdateMemberRoleRequest. role must be EDITOR or VIEWER (checked in MemberService); never ADMIN. */
public record UpdateMemberRoleRequest(@NotNull(message = "role is required") WorkspaceRole role) {
}
