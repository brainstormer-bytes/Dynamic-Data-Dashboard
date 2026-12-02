package com.axlero.dashboard.Criteria_API.workspace.service;

import com.axlero.dashboard.Criteria_API.pagination.PageResponse;
import com.axlero.dashboard.Criteria_API.workspace.dto.WorkspaceResponse;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import com.axlero.dashboard.Criteria_API.workspace.member.entity.WorkspaceMember;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.workspace.repository.PendingWorkspaceRow;
import com.axlero.dashboard.Criteria_API.authentication.repository.UserRepository;
import com.axlero.dashboard.Criteria_API.workspace.member.repository.WorkspaceMemberRepository;
import com.axlero.dashboard.Criteria_API.workspace.repository.WorkspaceRepository;
import com.axlero.dashboard.Criteria_API.trash.service.SoftDeletePolicy;
import lombok.RequiredArgsConstructor;
import com.axlero.dashboard.Criteria_API.audit.listener.AuditWriter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class WorkspaceService {

    /** Workspaces a user may create, counted by created_by_user_id, workspaces pending deletion included. */
    public static final int MAX_WORKSPACES_PER_USER = 5;

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final WorkspaceAccessService accessService;
    private final AuditWriter auditWriter;

    /** Workspaces the caller belongs to, or (deleted = true) the ones pending deletion where the caller is the ADMIN. */
    @Transactional(readOnly = true)
    public PageResponse<WorkspaceResponse> list(Long userId, boolean deleted, int page, int size) {
        PageRequest pageRequest = PageResponse.pageRequest(page, size);
        if (deleted) {
            Page<PendingWorkspaceRow> rows =
                    workspaceRepository.findPendingForAdmin(userId, SoftDeletePolicy.cutoff(), pageRequest);
            return PageResponse.from(rows.map(row -> new WorkspaceResponse(row.getId(), row.getName(), WorkspaceRole.ADMIN)));
        }
        return PageResponse.from(memberRepository.findActiveForUser(userId, pageRequest));
    }

    /** The creator becomes the ADMIN. The user row is locked first so parallel creates cannot both pass the limit. */
    @Transactional
    public WorkspaceResponse create(Long userId, String name) {
        User creator = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> ApiException.unauthorized("Authentication required"));
        if (workspaceRepository.countIncludingDeletedByCreatedByUserId(userId) >= MAX_WORKSPACES_PER_USER) {
            throw ApiException.conflict("You can create at most " + MAX_WORKSPACES_PER_USER
                    + " workspaces (workspaces pending deletion still count)");
        }

        Workspace workspace = new Workspace();
        workspace.setCreatedBy(creator);
        workspace.setName(name);
        workspace = workspaceRepository.saveAndFlush(workspace);

        WorkspaceMember admin = new WorkspaceMember();
        admin.setWorkspace(workspace);
        admin.setUser(creator);
        admin.setRole(WorkspaceRole.ADMIN);
        memberRepository.saveAndFlush(admin); // uq_workspace_one_admin guards "exactly one ADMIN"

        return new WorkspaceResponse(workspace.getId(), workspace.getName(), WorkspaceRole.ADMIN);
    }

    /** Soft delete (ADMIN only): hidden at once, restorable for 10 hours. The name must be typed exactly. */
    @Transactional
    public void softDelete(Long userId, Long workspaceId, String confirmName) {
        WorkspaceAccess access = accessService.requireRoleForUpdate(workspaceId, userId, WorkspaceRole.ADMIN);
        Workspace workspace = access.workspace();
        if (!workspace.getName().equals(confirmName)) {
            throw ApiException.invalidField("confirmName", "confirmName must match the workspace name exactly");
        }
        workspace.setDeleted(true);
        workspace.setDeletedAt(Instant.now());
        workspaceRepository.saveAndFlush(workspace);
    }

    @Transactional
    public void restore(Long userId, Long workspaceId) {
        accessService.requireAdminOfPendingDeletion(workspaceId, userId);
        if (workspaceRepository.restorePending(workspaceId, SoftDeletePolicy.cutoff()) != 1) {
            throw WorkspaceAccessService.notFound(workspaceId); // confirmed or expired in the meantime
        }
        auditWriter.record("RESTORE", "WORKSPACE", String.valueOf(workspaceId), workspaceId);   // native update: JPA cannot see it
    }

    /** Removes the workspace for good now (ON DELETE CASCADE does the rest). It can no longer be restored. */
    @Transactional
    public void confirmDelete(Long userId, Long workspaceId) {
        accessService.requireAdminOfPendingDeletion(workspaceId, userId);
        // Written first, while the workspace row still exists: the FK is ON DELETE SET NULL, so the delete below leaves
        // this row behind with workspace_id NULL (readable by PLATFORM_ADMIN only). If the delete fails, all rolls back.
        auditWriter.record("CONFIRM_DELETE", "WORKSPACE", String.valueOf(workspaceId), workspaceId);
        if (workspaceRepository.deletePending(workspaceId, SoftDeletePolicy.cutoff()) != 1) {
            throw WorkspaceAccessService.notFound(workspaceId);
        }
    }
}
