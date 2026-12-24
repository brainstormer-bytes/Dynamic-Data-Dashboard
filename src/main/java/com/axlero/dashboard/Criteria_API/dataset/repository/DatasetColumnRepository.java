package com.axlero.dashboard.Criteria_API.dataset.repository;

import com.axlero.dashboard.Criteria_API.dataset.entity.DatasetColumn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** Columns are only ever reached through a dataset that was loaded with its workspace id. */
public interface DatasetColumnRepository extends JpaRepository<DatasetColumn, Long> {

    @Query("select c from DatasetColumn c where c.dataset.id = :datasetId order by c.id")
    List<DatasetColumn> findByDatasetId(@Param("datasetId") Long datasetId);

    @Query("select c from DatasetColumn c where c.dataset.id in :datasetIds order by c.id")
    List<DatasetColumn> findByDatasetIds(@Param("datasetIds") Collection<Long> datasetIds);
}
