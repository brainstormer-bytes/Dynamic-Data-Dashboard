package com.axlero.dashboard.Criteria_API.audit.repository;

import com.axlero.dashboard.Criteria_API.audit.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Read side only; nothing in the code base updates or deletes audit rows (and V5 forbids it in the database). */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {
}
