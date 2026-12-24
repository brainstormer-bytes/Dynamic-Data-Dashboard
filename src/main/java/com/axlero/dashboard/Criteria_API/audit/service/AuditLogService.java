package com.axlero.dashboard.Criteria_API.audit.service;

import com.axlero.dashboard.Criteria_API.audit.dto.AuditLogResponse;
import com.axlero.dashboard.Criteria_API.pagination.PageResponse;
import com.axlero.dashboard.Criteria_API.audit.entity.AuditLog;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.audit.repository.AuditLogRepository;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Read side of AUDIT_LOGS, newest first. A workspace ADMIN reads the rows of their own workspace (workspace_id of the
 * path, so rows of other workspaces and rows whose workspace was deleted for good are out of reach). The platform-wide
 * read has no permission check here: the controller requires PLATFORM_ADMIN. Filters are bound as parameters
 * through the Criteria API; nothing from the request is concatenated into a query.
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final WorkspaceAccessService accessService;

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> listForWorkspace(Long callerId, Long workspaceId, String entityType,
                                                           Long userId, int page, int size) {
        PageRequest pageRequest = newestFirst(page, size);
        String type = normalise(entityType);
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.ADMIN);
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("workspaceId"), workspaceId));
            if (type != null) {
                predicates.add(cb.equal(root.get("entityType"), type));
            }
            if (userId != null) {
                predicates.add(cb.equal(root.get("userId"), userId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return PageResponse.from(auditLogRepository.findAll(spec, pageRequest).map(AuditLogResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> listAll(String entityType, String entityId, Long userId, int page, int size) {
        PageRequest pageRequest = newestFirst(page, size);
        String type = normalise(entityType);
        String id = entityId == null || entityId.isBlank() ? null : entityId.trim();
        if (id != null && id.length() > 36) {
            throw ApiException.invalidField("entityId", "entityId must be at most 36 characters");
        }
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (type != null) {
                predicates.add(cb.equal(root.get("entityType"), type));
            }
            if (id != null) {
                predicates.add(cb.equal(root.get("entityId"), id));
            }
            if (userId != null) {
                predicates.add(cb.equal(root.get("userId"), userId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return PageResponse.from(auditLogRepository.findAll(spec, pageRequest).map(AuditLogResponse::from));
    }

    private static PageRequest newestFirst(int page, int size) {
        PageRequest base = PageResponse.pageRequest(page, size);
        return PageRequest.of(base.getPageNumber(), base.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    }

    private static String normalise(String entityType) {
        if (entityType == null || entityType.isBlank()) {
            return null;
        }
        String type = entityType.trim().toUpperCase(Locale.ROOT);
        if (type.length() > 50) {
            throw ApiException.invalidField("entityType", "entityType must be at most 50 characters");
        }
        return type;
    }
}
