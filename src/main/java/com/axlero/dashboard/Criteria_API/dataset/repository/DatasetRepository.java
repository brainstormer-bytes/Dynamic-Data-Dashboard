package com.axlero.dashboard.Criteria_API.dataset.repository;

import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DatasetRepository extends JpaRepository<Dataset, Long> {

    /** The only way to load one dataset by id: an id from another workspace finds nothing (tenant isolation). */
    Optional<Dataset> findByIdAndWorkspaceId(Long id, Long workspaceId);

    /** Dataset keys are unique per workspace (uq_datasets_workspace_key), never globally. */
    Optional<Dataset> findByWorkspaceIdAndDatasetKey(Long workspaceId, String datasetKey);

    List<Dataset> findByWorkspaceIdOrderByNameAscIdAsc(Long workspaceId);

    long countByWorkspaceId(Long workspaceId);
}
