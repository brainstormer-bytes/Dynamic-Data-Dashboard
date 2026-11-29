package com.axlero.dashboard.Criteria_API.repository;

import com.axlero.dashboard.Criteria_API.entity.WidgetConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface WidgetConfigRepository extends JpaRepository<WidgetConfig, UUID> {

    /** Quota count: active AND soft-deleted rows (native, see DashboardRepository). */
    @Query(value = "select count(*) from widget_configs where dashboard_id = :dashboardId", nativeQuery = true)
    long countIncludingDeletedByDashboardId(@Param("dashboardId") UUID dashboardId);
}
