package com.axlero.dashboard.Criteria_API.workspace.member.service;

import com.axlero.dashboard.Criteria_API.workspace.member.dto.AddMemberRequest;
import com.axlero.dashboard.Criteria_API.workspace.member.dto.MemberResponse;
import com.axlero.dashboard.Criteria_API.workspace.member.dto.UpdateMemberRoleRequest;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.workspace.member.entity.WorkspaceMember;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.authentication.repository.UserRepository;
import com.axlero.dashboard.Criteria_API.workspace.member.repository.WorkspaceMemberRepository;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccess;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import lombok.RequiredArgsConstructor;
import com.axlero.dashboard.Criteria_API.audit.listener.AuditWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Members of a workspace. Every method starts with WorkspaceAccessService; every change takes the workspace row lock,
 * so concurrent changes run one after the other.
 *
 * Invariants kept here (and by uq_workspace_one_admin in the database):
 * - exactly one ADMIN. Nobody becomes ADMIN through add or update; only transferOwnership moves the role.
 * - the ADMIN cannot change their own role or be removed (there is no other ADMIN to take over).
 * - at most 15 members including the ADMIN.
 */
@Service
@RequiredArgsConstructor
public class MemberService {

    public static final int MAX_MEMBERS = 15;

    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final WorkspaceAccessService accessService;
    private final AuditWriter auditWriter;

    @Transactional(readOnly = true)
    public List<MemberResponse> list(Long callerId, Long workspaceId) {
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.VIEWER);
        return memberRepository.findAllWithUser(workspaceId).stream().map(MemberResponse::from).toList();
    }

    /** No invite flow: the user must already be registered (looked up by e-mail), otherwise 404. */
    @Transactional
    public MemberResponse add(Long callerId, Long workspaceId, AddMemberRequest request) {
        WorkspaceAccess access = accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);
        WorkspaceRole role = assignableRole(request.role());
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> ApiException.notFound("No registered user with that e-mail"));

        Long wsId = access.workspace().getId();
        if (memberRepository.findByWorkspaceIdAndUserId(wsId, user.getId()).isPresent()) {
            throw ApiException.conflict("User is already a member of this workspace");
        }
        if (memberRepository.countByWorkspaceId(wsId) >= MAX_MEMBERS) {
            throw ApiException.conflict("A workspace can have at most " + MAX_MEMBERS + " members (including the ADMIN)");
        }

        WorkspaceMember member = new WorkspaceMember();
        member.setWorkspace(access.workspace());
        member.setUser(user);
        member.setRole(role);
        return MemberResponse.from(memberRepository.saveAndFlush(member));
    }

    /** Editor / Viewer only. Making someone ADMIN, or changing the ADMIN's own role, is refused (400). */
    @Transactional
    public MemberResponse updateRole(Long callerId, Long workspaceId, Long targetUserId, UpdateMemberRoleRequest request) {
        WorkspaceAccess access = accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);
        WorkspaceRole newRole = assignableRole(request.role());
        if (targetUserId.equals(callerId)) {
            throw ApiException.badRequest("The ADMIN's own role cannot be changed. Use transfer-ownership to hand over the workspace");
        }
        WorkspaceMember target = memberRepository.findByWorkspaceIdAndUserId(access.workspace().getId(), targetUserId)
                .orElseThrow(MemberService::memberNotFound);
        if (target.getRole() == WorkspaceRole.ADMIN) {
            throw ApiException.badRequest("The ADMIN's role cannot be changed"); // unreachable with one ADMIN; kept as a guard
        }
        target.setRole(newRole);
        return MemberResponse.from(memberRepository.saveAndFlush(target));
    }

    @Transactional
    public void remove(Long callerId, Long workspaceId, Long targetUserId) {
        WorkspaceAccess access = accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);
        if (targetUserId.equals(callerId)) {
            throw ApiException.badRequest("The ADMIN cannot be removed. Transfer ownership first");
        }
        WorkspaceMember target = memberRepository.findByWorkspaceIdAndUserId(access.workspace().getId(), targetUserId)
                .orElseThrow(MemberService::memberNotFound);
        if (target.getRole() == WorkspaceRole.ADMIN) {
            throw ApiException.badRequest("The ADMIN cannot be removed"); // guard, see updateRole
        }
        memberRepository.delete(target);
        memberRepository.flush();
    }

    /**
     * One transaction: the caller (ADMIN) becomes EDITOR and the chosen member becomes ADMIN. The two UPDATEs run in
     * that order on purpose (demote, flush, promote): the partial unique index allows only one ADMIN at any moment.
     * created_by_user_id is not touched.
     */
    @Transactional
    public void transferOwnership(Long callerId, Long workspaceId, Long newAdminUserId) {
        WorkspaceAccess access = accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);
        if (newAdminUserId.equals(callerId)) {
            throw ApiException.invalidField("newAdminUserId", "You already are the ADMIN of this workspace");
        }
        WorkspaceMember target = memberRepository.findByWorkspaceIdAndUserId(access.workspace().getId(), newAdminUserId)
                .orElseThrow(() -> ApiException.invalidField("newAdminUserId", "The new ADMIN must already be a member"));

        WorkspaceMember current = access.membership();
        current.setRole(WorkspaceRole.EDITOR);
        memberRepository.saveAndFlush(current);
        target.setRole(WorkspaceRole.ADMIN);
        memberRepository.saveAndFlush(target);
        // the two role changes are logged as MEMBER updates by the listener; this is the one entry that says why
        auditWriter.record("TRANSFER_OWNERSHIP", "WORKSPACE", String.valueOf(workspaceId), workspaceId);
    }

    private static WorkspaceRole assignableRole(WorkspaceRole role) {
        if (role == null) {
            throw ApiException.invalidField("role", "role is required");
        }
        if (role == WorkspaceRole.ADMIN) {
            throw ApiException.invalidField("role",
                    "role must be EDITOR or VIEWER. Use transfer-ownership to make someone ADMIN");
        }
        return role;
    }

    private static ApiException memberNotFound() {
        return ApiException.notFound("Member not found in this workspace");
    }
}
