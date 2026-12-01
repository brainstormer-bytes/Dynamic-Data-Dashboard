package com.axlero.dashboard.Criteria_API.service;

import com.axlero.dashboard.Criteria_API.entity.Workspace;
import com.axlero.dashboard.Criteria_API.entity.WorkspaceMember;
import com.axlero.dashboard.Criteria_API.enums.WorkspaceRole;

/** Proof that the caller is a member of the workspace with at least the requested role. */
public record WorkspaceAccess(Workspace workspace, WorkspaceMember membership) {

    public WorkspaceRole role() {
        return membership.getRole();
    }

    public Long userId() {
        return membership.getUser().getId();
    }
}
