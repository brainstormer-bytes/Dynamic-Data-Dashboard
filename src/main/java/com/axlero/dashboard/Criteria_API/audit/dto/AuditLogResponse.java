package com.axlero.dashboard.Criteria_API.audit.dto;

import com.axlero.dashboard.Criteria_API.audit.entity.AuditLog;

import java.time.temporal.ChronoUnit;

/** Contract: openapi AuditLogResponse. workspaceId is null after the workspace was permanently deleted. */
public record AuditLogResponse(Long id, Long userId, Long workspaceId, String action, String entityType,
                               String entityId, String createdAt) {

    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(log.getId(), log.getUserId(), log.getWorkspaceId(), log.getAction(),
                log.getEntityType(), log.getEntityId(), log.getCreatedAt().truncatedTo(ChronoUnit.SECONDS).toString());
    }
}
