package com.axlero.dashboard.Criteria_API.widget.repository;

import com.axlero.dashboard.Criteria_API.widget.entity.WidgetConfig;
import com.axlero.dashboard.Criteria_API.trash.repository.TrashRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WidgetConfigRepository extends JpaRepository<WidgetConfig, UUID> {

    /** The only way to load one widget: an id from another workspace finds nothing (tenant isolation). */
    Optional<WidgetConfig> findByIdAndWorkspaceId(UUID id, Long workspaceId);

    /** Quota count: active AND soft-deleted rows (native, see DashboardRepository). */
    @Query(value = "select count(*) from widget_configs where dashboard_id = :dashboardId", nativeQuery = true)
    long countIncludingDeletedByDashboardId(@Param("dashboardId") UUID dashboardId);

    /** Widget of THIS dashboard of THIS workspace. */
    Optional<WidgetConfig> findByIdAndWorkspaceIdAndDashboardId(UUID id, Long workspaceId, UUID dashboardId);

    @Query("select w from WidgetConfig w where w.workspace.id = :workspaceId and w.dashboard.id = :dashboardId order by w.createdAt, w.id")
    List<WidgetConfig> findActiveByDashboard(@Param("workspaceId") Long workspaceId, @Param("dashboardId") UUID dashboardId);

    /** [dashboardId, count] for the active widgets of several dashboards (DashboardSummary.widgetCount). */
    @Query("select w.dashboard.id, count(w) from WidgetConfig w where w.dashboard.id in :dashboardIds group by w.dashboard.id")
    List<Object[]> countActiveByDashboardIds(@Param("dashboardIds") Collection<UUID> dashboardIds);

    // ---- trash: only widgets whose dashboard is still active (a deleted dashboard takes its widgets with it)

    @Query(value = "select cast(w.id as varchar) as \"id\", w.widget_name as \"name\", cast(w.dashboard_id as varchar) as \"dashboardId\", "
            + "cast(floor(extract(epoch from w.deleted_at) * 1000) as bigint) as \"deletedAtMillis\" "
            + "from widget_configs w join dashboards d on d.id = w.dashboard_id and d.workspace_id = w.workspace_id "
            + "where w.workspace_id = :workspaceId and w.is_deleted = true and w.deleted_at > :cutoff and d.is_deleted = false "
            + "order by w.deleted_at desc", nativeQuery = true)
    List<TrashRow> findPending(@Param("workspaceId") Long workspaceId, @Param("cutoff") Instant cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update widget_configs set is_deleted = false, deleted_at = null, updated_at = now() "
            + "where id = :id and workspace_id = :workspaceId and dashboard_id = :dashboardId "
            + "and is_deleted = true and deleted_at > :cutoff "
            + "and exists (select 1 from dashboards d where d.id = :dashboardId and d.workspace_id = :workspaceId and d.is_deleted = false)",
            nativeQuery = true)
    int restorePending(@Param("id") UUID id, @Param("workspaceId") Long workspaceId,
                       @Param("dashboardId") UUID dashboardId, @Param("cutoff") Instant cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "delete from widget_configs where id = :id and workspace_id = :workspaceId and dashboard_id = :dashboardId "
            + "and is_deleted = true and deleted_at > :cutoff "
            + "and exists (select 1 from dashboards d where d.id = :dashboardId and d.workspace_id = :workspaceId and d.is_deleted = false)",
            nativeQuery = true)
    int deletePending(@Param("id") UUID id, @Param("workspaceId") Long workspaceId,
                      @Param("dashboardId") UUID dashboardId, @Param("cutoff") Instant cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "delete from widget_configs where is_deleted = true and deleted_at <= :cutoff",
            nativeQuery = true)
    int purgeExpired(@Param("cutoff") Instant cutoff);
}
