package com.axlero.dashboard.Criteria_API.repository;

import com.axlero.dashboard.Criteria_API.entity.Dashboard;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
