package com.axlero.dashboard.Criteria_API.dataset.repository;

import com.axlero.dashboard.Criteria_API.dataset.entity.SalesRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SalesRecordRepository extends JpaRepository<SalesRecord, Long> {
}
