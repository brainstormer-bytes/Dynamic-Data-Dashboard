package com.axlero.dashboard.Criteria_API.workspace.member.repository;

import com.axlero.dashboard.Criteria_API.workspace.dto.WorkspaceResponse;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import com.axlero.dashboard.Criteria_API.workspace.member.entity.WorkspaceMember;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMember, Long> {

    boolean existsByWorkspaceAndUser(Workspace w, User u);

    /** Tenant-scoped lookup of one membership row: an id from another workspace finds nothing. */
    Optional<WorkspaceMember> findByIdAndWorkspaceId(Long id, Long workspaceId);

    /** The key of every access check: (workspace, user). There is no lookup by user id alone. */
    Optional<WorkspaceMember> findByWorkspaceIdAndUserId(Long workspaceId, Long userId);

    long countByWorkspaceId(Long workspaceId);

    @Query("select m from WorkspaceMember m join fetch m.user where m.workspace.id = :workspaceId order by m.joinedAt, m.id")
    List<WorkspaceMember> findAllWithUser(@Param("workspaceId") Long workspaceId);

    /** Workspaces the user belongs to, with the user's own role. Soft-deleted workspaces are left out. */
    @Query(value = "select new com.axlero.dashboard.Criteria_API.workspace.dto.WorkspaceResponse(w.id, w.name, m.role) "
            + "from WorkspaceMember m join m.workspace w "
            + "where m.user.id = :userId and w.deleted = false order by w.name, w.id",
            countQuery = "select count(m) from WorkspaceMember m join m.workspace w "
                    + "where m.user.id = :userId and w.deleted = false")
    Page<WorkspaceResponse> findActiveForUser(@Param("userId") Long userId, Pageable pageable);
}
