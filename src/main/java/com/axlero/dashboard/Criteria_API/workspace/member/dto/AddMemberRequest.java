package com.axlero.dashboard.Criteria_API.workspace.member.dto;

import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/** Contract: openapi AddMemberRequest. role must be EDITOR or VIEWER (checked in MemberService); never ADMIN. */
public record AddMemberRequest(
        @NotBlank(message = "email is required")
        @Size(max = 254, message = "email must be at most 254 characters")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$", message = "email must be a valid address")
        String email,
        @NotNull(message = "role is required")
        WorkspaceRole role) {

    public AddMemberRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
