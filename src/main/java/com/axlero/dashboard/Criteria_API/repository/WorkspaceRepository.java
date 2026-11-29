package com.axlero.dashboard.Criteria_API.repository;

import com.axlero.dashboard.Criteria_API.entity.Workspace;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {

    /** Quota count (5 per user): active AND soft-deleted workspaces the user created (native, see DashboardRepository). */
    @Query(value = "select count(*) from workspaces where created_by_user_id = :userId", nativeQuery = true)
    long countIncludingDeletedByCreatedByUserId(@Param("userId") Long userId);
}
