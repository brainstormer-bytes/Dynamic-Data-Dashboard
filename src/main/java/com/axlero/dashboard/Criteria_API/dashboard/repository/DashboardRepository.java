package com.axlero.dashboard.Criteria_API.dashboard.repository;

import com.axlero.dashboard.Criteria_API.dashboard.entity.Dashboard;
import com.axlero.dashboard.Criteria_API.trash.repository.TrashRow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DashboardRepository extends JpaRepository<Dashboard, UUID> {

    /** The only way to load one dashboard: a dashboard id from another workspace finds nothing (tenant isolation). */
    Optional<Dashboard> findByIdAndWorkspaceId(UUID id, Long workspaceId);

    /**
     * Quota count: active AND soft-deleted rows. Native on purpose, because @SQLRestriction on the entity
     * hides soft-deleted rows from every JPQL / derived query.
     */
    @Query(value = "select count(*) from dashboards where workspace_id = :workspaceId", nativeQuery = true)
    long countIncludingDeletedByWorkspaceId(@Param("workspaceId") Long workspaceId);

    /** One page of the workspace's ACTIVE dashboards. */
    Page<Dashboard> findByWorkspaceId(Long workspaceId, Pageable pageable);

    // ---- trash (native: the entity hides soft-deleted rows). Every statement carries workspace_id, so an id from
    // another workspace matches nothing. "Pending" = deleted_at after the cutoff (now - 10 hours).

    @Query(value = "select cast(d.id as varchar) as \"id\", d.name as \"name\", cast(null as varchar) as \"dashboardId\", "
            + "cast(floor(extract(epoch from d.deleted_at) * 1000) as bigint) as \"deletedAtMillis\" "
            + "from dashboards d where d.workspace_id = :workspaceId and d.is_deleted = true and d.deleted_at > :cutoff "
            + "order by d.deleted_at desc", nativeQuery = true)
    List<TrashRow> findPending(@Param("workspaceId") Long workspaceId, @Param("cutoff") Instant cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update dashboards set is_deleted = false, deleted_at = null, updated_at = now() "
            + "where id = :id and workspace_id = :workspaceId and is_deleted = true and deleted_at > :cutoff", nativeQuery = true)
    int restorePending(@Param("id") UUID id, @Param("workspaceId") Long workspaceId, @Param("cutoff") Instant cutoff);

    /** Permanent delete; ON DELETE CASCADE removes the dashboard's widgets. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "delete from dashboards where id = :id and workspace_id = :workspaceId "
            + "and is_deleted = true and deleted_at > :cutoff", nativeQuery = true)
    int deletePending(@Param("id") UUID id, @Param("workspaceId") Long workspaceId, @Param("cutoff") Instant cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "delete from dashboards where is_deleted = true and deleted_at <= :cutoff",
            nativeQuery = true)
    int purgeExpired(@Param("cutoff") Instant cutoff);
}
