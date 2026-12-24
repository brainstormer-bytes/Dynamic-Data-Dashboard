package com.axlero.dashboard.Criteria_API.dashboard.service;

import com.axlero.dashboard.Criteria_API.dashboard.dto.DashboardRequest;
import com.axlero.dashboard.Criteria_API.dashboard.dto.DashboardResponse;
import com.axlero.dashboard.Criteria_API.dashboard.dto.DashboardSummary;
import com.axlero.dashboard.Criteria_API.pagination.PageResponse;
import com.axlero.dashboard.Criteria_API.widget.dto.WidgetResponse;
import com.axlero.dashboard.Criteria_API.dashboard.entity.Dashboard;
import com.axlero.dashboard.Criteria_API.datetime.DateTimeFormat;
import com.axlero.dashboard.Criteria_API.widget.service.WidgetMapper;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.dashboard.repository.DashboardRepository;
import com.axlero.dashboard.Criteria_API.authentication.repository.UserRepository;
import com.axlero.dashboard.Criteria_API.widget.repository.WidgetConfigRepository;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccess;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Dashboards. Reads need VIEWER, changes EDITOR. Every dashboard is loaded with findByIdAndWorkspaceId and the workspace
 * id of the access check, never with the id from the URL alone. Deleting is a soft delete; the widgets are not touched,
 * they disappear with the dashboard because every widget lookup starts from an active dashboard.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    /** Per workspace, counted with COUNT(*) including dashboards pending deletion. */
    public static final int MAX_DASHBOARDS_PER_WORKSPACE = 10;

    private final DashboardRepository dashboardRepository;
    private final WidgetConfigRepository widgetRepository;
    private final UserRepository userRepository;
    private final WorkspaceAccessService accessService;

    @Transactional(readOnly = true)
    public PageResponse<DashboardSummary> list(Long callerId, Long workspaceId, int page, int size) {
        PageRequest base = PageResponse.pageRequest(page, size);
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.VIEWER);

        PageRequest sorted = PageRequest.of(base.getPageNumber(), base.getPageSize(),
                Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.asc("id")));
        Page<Dashboard> dashboards = dashboardRepository.findByWorkspaceId(workspaceId, sorted);
        Map<UUID, Long> widgetCounts = widgetCounts(dashboards.getContent());
        return PageResponse.from(dashboards.map(d -> new DashboardSummary(d.getId(), workspaceId, d.getName(),
                d.getDescription(), widgetCounts.getOrDefault(d.getId(), 0L), DateTimeFormat.of(d.getUpdatedAt()))));
    }

    @Transactional(readOnly = true)
    public DashboardResponse get(Long callerId, Long workspaceId, UUID dashboardId) {
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.VIEWER);
        Dashboard dashboard = find(workspaceId, dashboardId);
        List<WidgetResponse> widgets = widgetRepository.findActiveByDashboard(workspaceId, dashboardId).stream()
                .map(WidgetMapper::toResponse).toList();
        return toResponse(dashboard, widgets);
    }

    @Transactional
    public DashboardResponse create(Long callerId, Long workspaceId, DashboardRequest request) {
        WorkspaceAccess access = accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.EDITOR);
        if (dashboardRepository.countIncludingDeletedByWorkspaceId(workspaceId) >= MAX_DASHBOARDS_PER_WORKSPACE) {
            throw ApiException.conflict("A workspace can have at most " + MAX_DASHBOARDS_PER_WORKSPACE
                    + " dashboards (dashboards pending deletion still count)");
        }
        Dashboard dashboard = new Dashboard();
        dashboard.setWorkspace(access.workspace());
        dashboard.setCreatedBy(userRepository.getReferenceById(callerId));
        dashboard.setName(request.name());
        dashboard.setDescription(request.description());
        return toResponse(dashboardRepository.saveAndFlush(dashboard), List.of());
    }

    @Transactional
    public DashboardResponse update(Long callerId, Long workspaceId, UUID dashboardId, DashboardRequest request) {
        accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.EDITOR);
        Dashboard dashboard = find(workspaceId, dashboardId);
        dashboard.setName(request.name());
        dashboard.setDescription(request.description());
        dashboard.setUpdatedAt(Instant.now());
        dashboardRepository.saveAndFlush(dashboard);
        List<WidgetResponse> widgets = widgetRepository.findActiveByDashboard(workspaceId, dashboardId).stream()
                .map(WidgetMapper::toResponse).toList();
        return toResponse(dashboard, widgets);
    }

    /** Soft delete: hidden at once, restorable by the ADMIN for 10 hours. */
    @Transactional
    public void delete(Long callerId, Long workspaceId, UUID dashboardId) {
        accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.EDITOR);
        Dashboard dashboard = find(workspaceId, dashboardId);
        dashboard.setDeleted(true);
        dashboard.setDeletedAt(Instant.now());
        dashboardRepository.saveAndFlush(dashboard);
    }

    // ------------------------------------------------------------ shared with WidgetService

    /** Active dashboard of THIS workspace, or 404 (also for a dashboard of another workspace and for a deleted one). */
    public Dashboard find(Long workspaceId, UUID dashboardId) {
        return dashboardRepository.findByIdAndWorkspaceId(dashboardId, workspaceId)
                .orElseThrow(() -> ApiException.notFound("Dashboard " + dashboardId + " not found"));
    }

    private Map<UUID, Long> widgetCounts(List<Dashboard> dashboards) {
        Map<UUID, Long> counts = new HashMap<>();
        if (dashboards.isEmpty()) {
            return counts;
        }
        for (Object[] row : widgetRepository.countActiveByDashboardIds(dashboards.stream().map(Dashboard::getId).toList())) {
            counts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private static DashboardResponse toResponse(Dashboard dashboard, List<WidgetResponse> widgets) {
        return new DashboardResponse(dashboard.getId(), dashboard.getWorkspace().getId(), dashboard.getName(),
                dashboard.getDescription(), widgets, DateTimeFormat.of(dashboard.getCreatedAt()), DateTimeFormat.of(dashboard.getUpdatedAt()));
    }
}
