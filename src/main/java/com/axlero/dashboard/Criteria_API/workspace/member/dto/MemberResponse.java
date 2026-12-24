package com.axlero.dashboard.Criteria_API.workspace.member.dto;

import com.axlero.dashboard.Criteria_API.workspace.member.entity.WorkspaceMember;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;

import java.time.temporal.ChronoUnit;

/** Contract: openapi MemberResponse. joinedAt is ISO-8601 UTC, e.g. 2026-11-20T10:15:30Z. */
public record MemberResponse(Long userId, String email, WorkspaceRole role, String joinedAt) {

    public static MemberResponse from(WorkspaceMember member) {
        return new MemberResponse(member.getUser().getId(), member.getUser().getEmail(), member.getRole(),
                member.getJoinedAt().truncatedTo(ChronoUnit.SECONDS).toString());
    }
}
