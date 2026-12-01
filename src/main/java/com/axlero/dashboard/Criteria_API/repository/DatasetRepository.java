package com.axlero.dashboard.Criteria_API.repository;

import com.axlero.dashboard.Criteria_API.entity.Dataset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DatasetRepository extends JpaRepository<Dataset, Long> {

    /** The only way to load one dataset: an id from another workspace finds nothing (tenant isolation). */
    Optional<Dataset> findByIdAndWorkspaceId(Long id, Long workspaceId);
}
