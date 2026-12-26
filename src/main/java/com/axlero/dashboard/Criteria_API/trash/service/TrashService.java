package com.axlero.dashboard.Criteria_API.trash.service;

import com.axlero.dashboard.Criteria_API.audit.listener.AuditWriter;
import com.axlero.dashboard.Criteria_API.trash.dto.TrashItem;
import com.axlero.dashboard.Criteria_API.trash.dto.TrashResponse;
import com.axlero.dashboard.Criteria_API.datetime.DateTimeFormat;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.dashboard.repository.DashboardRepository;
import com.axlero.dashboard.Criteria_API.trash.repository.TrashRow;
import com.axlero.dashboard.Criteria_API.widget.repository.WidgetConfigRepository;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Trash of dashboards and widgets pending deletion (ADMIN only). Restore and confirm-delete are single native statements
 * that carry the workspace id and the 10-hour cutoff: 1 row = done, 0 rows = not pending, expired, or not in this
 * workspace (404). A widget under a deleted dashboard is not listed and cannot be restored on its own; restoring the
 * dashboard brings it back. JPA callbacks do not see native statements, so RESTORE and CONFIRM_DELETE are written to the
 * audit log here.
 */
@Service
@RequiredArgsConstructor
public class TrashService {

    private final DashboardRepository dashboardRepository;
    private final WidgetConfigRepository widgetRepository;
    private final WorkspaceAccessService accessService;
    private final AuditWriter auditWriter;

    @Transactional(readOnly = true)
    public TrashResponse list(Long callerId, Long workspaceId) {
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.ADMIN);
        Instant cutoff = SoftDeletePolicy.cutoff();
        List<TrashItem> items = new ArrayList<>();
        for (TrashRow row : dashboardRepository.findPending(workspaceId, cutoff)) {
            items.add(item("DASHBOARD", row));
        }
        for (TrashRow row : widgetRepository.findPending(workspaceId, cutoff)) {
            items.add(item("WIDGET", row));
        }
        items.sort(Comparator.comparing(TrashItem::deletedAt).reversed());
        return new TrashResponse(items);
    }

    @Transactional
    public void restoreDashboard(Long callerId, Long workspaceId, UUID dashboardId) {
        accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);
        if (dashboardRepository.restorePending(dashboardId, workspaceId, SoftDeletePolicy.cutoff()) != 1) {
            throw ApiException.notFound("Dashboard " + dashboardId + " not found");
        }
        auditWriter.record("RESTORE", "DASHBOARD", dashboardId.toString(), workspaceId);
    }

    @Transactional
    public void confirmDeleteDashboard(Long callerId, Long workspaceId, UUID dashboardId) {
        accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);
        if (dashboardRepository.deletePending(dashboardId, workspaceId, SoftDeletePolicy.cutoff()) != 1) {
            throw ApiException.notFound("Dashboard " + dashboardId + " not found");
        }
        auditWriter.record("CONFIRM_DELETE", "DASHBOARD", dashboardId.toString(), workspaceId);
    }

    @Transactional
    public void restoreWidget(Long callerId, Long workspaceId, UUID dashboardId, UUID widgetId) {
        accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);
        if (widgetRepository.restorePending(widgetId, workspaceId, dashboardId, SoftDeletePolicy.cutoff()) != 1) {
            throw ApiException.notFound("Widget " + widgetId + " not found");
        }
        auditWriter.record("RESTORE", "WIDGET", widgetId.toString(), workspaceId);
    }

    @Transactional
    public void confirmDeleteWidget(Long callerId, Long workspaceId, UUID dashboardId, UUID widgetId) {
        accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.ADMIN);
        if (widgetRepository.deletePending(widgetId, workspaceId, dashboardId, SoftDeletePolicy.cutoff()) != 1) {
            throw ApiException.notFound("Widget " + widgetId + " not found");
        }
        auditWriter.record("CONFIRM_DELETE", "WIDGET", widgetId.toString(), workspaceId);
    }

    private static TrashItem item(String type, TrashRow row) {
        Instant deletedAt = Instant.ofEpochMilli(row.getDeletedAtMillis());
        return new TrashItem(row.getId(), type, row.getName(), row.getDashboardId(),
                DateTimeFormat.of(deletedAt), DateTimeFormat.of(deletedAt.plus(SoftDeletePolicy.WINDOW)));
    }
}
