package com.axlero.dashboard.Criteria_API.workspace.repository;

import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {

    /** Quota count (5 per user): active AND soft-deleted workspaces the user created (native, see DashboardRepository). */
    @Query(value = "select count(*) from workspaces where created_by_user_id = :userId", nativeQuery = true)
    long countIncludingDeletedByCreatedByUserId(@Param("userId") Long userId);

    /**
     * SELECT ... FOR UPDATE on an ACTIVE workspace (soft-deleted rows are hidden by @SQLRestriction). Every member
     * change and the workspace delete take this lock first, so two concurrent changes on one workspace run one after
     * the other: the 15-member limit and "exactly one ADMIN" cannot be broken by a race.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Workspace w where w.id = :id")
    Optional<Workspace> findByIdForUpdate(@Param("id") Long id);

    // ---- pending deletion. Native on purpose: the entity hides soft-deleted rows. "Pending" = is_deleted and
    // deleted_at after the cutoff (now - 10 hours). Older rows are treated as gone (404) even before the purge job runs.

    @Query(value = "select count(*) from workspaces where id = :id and is_deleted = true and deleted_at > :cutoff",
            nativeQuery = true)
    long countPendingDeletion(@Param("id") Long id, @Param("cutoff") Instant cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update workspaces set is_deleted = false, deleted_at = null "
            + "where id = :id and is_deleted = true and deleted_at > :cutoff", nativeQuery = true)
    int restorePending(@Param("id") Long id, @Param("cutoff") Instant cutoff);

    /** Permanent delete; ON DELETE CASCADE removes members, datasets, sales rows, dashboards and widgets. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "delete from workspaces where id = :id and is_deleted = true and deleted_at > :cutoff",
            nativeQuery = true)
    int deletePending(@Param("id") Long id, @Param("cutoff") Instant cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "delete from workspaces where is_deleted = true and deleted_at <= :cutoff",
            nativeQuery = true)
    int purgeExpired(@Param("cutoff") Instant cutoff);

    @Query(value = "select w.id as id, w.name as name from workspaces w "
            + "join workspace_members m on m.workspace_id = w.id "
            + "where m.user_id = :userId and m.role = 'ADMIN' and w.is_deleted = true and w.deleted_at > :cutoff "
            + "order by w.deleted_at desc, w.id",
            countQuery = "select count(*) from workspaces w "
                    + "join workspace_members m on m.workspace_id = w.id "
                    + "where m.user_id = :userId and m.role = 'ADMIN' and w.is_deleted = true and w.deleted_at > :cutoff",
            nativeQuery = true)
    Page<PendingWorkspaceRow> findPendingForAdmin(@Param("userId") Long userId, @Param("cutoff") Instant cutoff,
                                                  Pageable pageable);
}
