package com.axlero.dashboard.Criteria_API.audit.controller;

import com.axlero.dashboard.Criteria_API.audit.dto.AuditLogResponse;
import com.axlero.dashboard.Criteria_API.pagination.PageResponse;
import com.axlero.dashboard.Criteria_API.audit.service.AuditLogService;
import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequiredArgsConstructor
public class AuditController {

    private final AuditLogService auditLogService;

    /** Workspace ADMIN: the log of their own workspace. */
    @GetMapping("/api/v1/workspaces/{workspaceId}/audit-logs")
    public ResponseEntity<PageResponse<AuditLogResponse>> workspaceLog(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long workspaceId,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(auditLogService.listForWorkspace(user.getId(), workspaceId, entityType, userId, page, size));
    }

    /** PLATFORM_ADMIN only (app.security.platform-admin-user-ids); includes rows whose workspace was deleted for good. */
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @GetMapping("/api/v1/audit-logs")
    public ResponseEntity<PageResponse<AuditLogResponse>> platformLog(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String entityId,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(auditLogService.listAll(entityType, entityId, userId, page, size));
    }
}
