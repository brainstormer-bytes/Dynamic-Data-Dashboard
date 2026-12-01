package com.axlero.dashboard.Criteria_API.dto;

import com.axlero.dashboard.Criteria_API.entity.WorkspaceMember;
import com.axlero.dashboard.Criteria_API.enums.WorkspaceRole;

import java.time.temporal.ChronoUnit;

/** Contract: openapi MemberResponse. joinedAt is ISO-8601 UTC, e.g. 2026-11-20T10:15:30Z. */
public record MemberResponse(Long userId, String email, WorkspaceRole role, String joinedAt) {

    public static MemberResponse from(WorkspaceMember member) {
        return new MemberResponse(member.getUser().getId(), member.getUser().getEmail(), member.getRole(),
                member.getJoinedAt().truncatedTo(ChronoUnit.SECONDS).toString());
    }
}
