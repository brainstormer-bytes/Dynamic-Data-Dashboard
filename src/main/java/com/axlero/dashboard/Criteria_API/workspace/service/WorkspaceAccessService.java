package com.axlero.dashboard.Criteria_API.workspace.service;

import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import com.axlero.dashboard.Criteria_API.workspace.member.entity.WorkspaceMember;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.workspace.member.repository.WorkspaceMemberRepository;
import com.axlero.dashboard.Criteria_API.workspace.repository.WorkspaceRepository;
import com.axlero.dashboard.Criteria_API.trash.service.SoftDeletePolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * THE place where workspace permissions are decided. Every workspace-scoped operation (members, datasets,
 * dashboards, widgets, queries, audit) must start with one of these calls.
 *
 * Rules (openapi 2.5.0): roles inherit upward VIEWER < EDITOR < ADMIN. A caller who is not a member gets 404, the same
 * answer as for a workspace that does not exist (so nobody can probe which ids exist). A member whose role is too low
 * gets 403. The decision uses ONLY the membership row of (workspace, user). The global Role (USER / PLATFORM_ADMIN)
 * is deliberately not a parameter here: PLATFORM_ADMIN never bypasses a workspace check.
 *
 * Everything after the check must be loaded through the tenant-scoped repository methods
 * (findByIdAndWorkspaceId) with the workspace id from the returned {@link WorkspaceAccess}, never with an id
 * taken from the URL or body on its own.
 */
@Service
@RequiredArgsConstructor
public class WorkspaceAccessService {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;

    /** Read-only check (also fine inside a bigger transaction). */
    @Transactional(readOnly = true)
    public WorkspaceAccess requireRole(Long workspaceId, Long userId, WorkspaceRole minimum) {
        return resolve(workspaceRepository.findById(workspaceId), workspaceId, userId, minimum);
    }

    /**
     * Check for changes: locks the workspace row first (SELECT ... FOR UPDATE) and checks the role AFTER the lock, so a
     * caller who was demoted or removed a moment ago cannot slip through. Must run inside the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public WorkspaceAccess requireRoleForUpdate(Long workspaceId, Long userId, WorkspaceRole minimum) {
        return resolve(workspaceRepository.findByIdForUpdate(workspaceId), workspaceId, userId, minimum);
    }

    /**
     * For restore / confirm-delete of a workspace that is pending deletion (hidden from normal lookups).
     * Not a member -> 404, not pending (active, expired or confirmed) -> 404, member but not ADMIN -> 403.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireAdminOfPendingDeletion(Long workspaceId, Long userId) {
        WorkspaceMember membership = memberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .orElseThrow(() -> notFound(workspaceId));
        if (workspaceRepository.countPendingDeletion(workspaceId, SoftDeletePolicy.cutoff()) != 1) {
            throw notFound(workspaceId);
        }
        if (membership.getRole() != WorkspaceRole.ADMIN) {
            throw tooLow(workspaceId, WorkspaceRole.ADMIN);
        }
    }

    private WorkspaceAccess resolve(Optional<Workspace> found, Long workspaceId, Long userId, WorkspaceRole minimum) {
        Workspace workspace = found.orElseThrow(() -> notFound(workspaceId));
        // tenant key = (workspace id, user id); there is no lookup by user id alone
        WorkspaceMember membership = memberRepository.findByWorkspaceIdAndUserId(workspace.getId(), userId)
                .orElseThrow(() -> notFound(workspaceId));
        if (rank(membership.getRole()) < rank(minimum)) {
            throw tooLow(workspaceId, minimum);
        }
        return new WorkspaceAccess(workspace, membership);
    }

    static int rank(WorkspaceRole role) {
        return switch (role) {
            case VIEWER -> 1;
            case EDITOR -> 2;
            case ADMIN -> 3;
        };
    }

    /** Same text for "no such workspace" and "you are not a member". */
    static ApiException notFound(Long workspaceId) {
        return ApiException.notFound("Workspace " + workspaceId + " not found");
    }

    private static ApiException tooLow(Long workspaceId, WorkspaceRole minimum) {
        return ApiException.forbidden("This action needs the " + minimum + " role in workspace " + workspaceId);
    }
}
