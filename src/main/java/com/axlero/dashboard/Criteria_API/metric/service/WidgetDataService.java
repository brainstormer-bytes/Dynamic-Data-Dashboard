package com.axlero.dashboard.Criteria_API.metric.service;

import com.axlero.dashboard.Criteria_API.dashboard.service.DashboardService;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricResult;
import com.axlero.dashboard.Criteria_API.widget.entity.WidgetConfig;
import com.axlero.dashboard.Criteria_API.widget.service.WidgetMapper;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.export.writer.CsvWriter;
import com.axlero.dashboard.Criteria_API.export.service.ExportFiles;
import com.axlero.dashboard.Criteria_API.export.enums.ExportFormat;
import com.axlero.dashboard.Criteria_API.export.writer.XlsxWriter;
import com.axlero.dashboard.Criteria_API.widget.repository.WidgetConfigRepository;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * The read side of widgets: preview a query (VIEWER), run a saved widget (VIEWER) and export it (EDITOR / ADMIN).
 * Export is the exfiltration and load risk of the API, so it needs EDITOR, always bypasses the cache, and stops at
 * app.export.max-rows (10,000) with a 400 that asks for filters.
 */
@Service
public class WidgetDataService {

    public record ExportFile(String fileName, ExportFormat format, byte[] bytes) {
    }

    private final WorkspaceAccessService accessService;
    private final DashboardService dashboardService;
    private final WidgetConfigRepository widgetRepository;
    private final MetricService metricService;
    private final int exportMaxRows;

    public WidgetDataService(WorkspaceAccessService accessService, DashboardService dashboardService,
                             WidgetConfigRepository widgetRepository, MetricService metricService,
                             @Value("${app.export.max-rows:10000}") int exportMaxRows) {
        this.accessService = accessService;
        this.dashboardService = dashboardService;
        this.widgetRepository = widgetRepository;
        this.metricService = metricService;
        this.exportMaxRows = exportMaxRows;
    }

    @Transactional(readOnly = true)
    public MetricResult preview(Long callerId, Long workspaceId, MetricQueryDto query) {
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.VIEWER);
        return metricService.query(workspaceId, query);
    }

    @Transactional(readOnly = true)
    public MetricResult data(Long callerId, Long workspaceId, UUID dashboardId, UUID widgetId) {
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.VIEWER);
        return metricService.query(workspaceId, savedQuery(workspaceId, dashboardId, widgetId));
    }

    @Transactional(readOnly = true)
    public ExportFile export(Long callerId, Long workspaceId, UUID dashboardId, UUID widgetId, ExportFormat format) {
        accessService.requireRole(workspaceId, callerId, WorkspaceRole.EDITOR);
        WidgetConfig widget = find(workspaceId, dashboardId, widgetId);
        MetricResult result = metricService.queryForExport(workspaceId, WidgetMapper.toResponse(widget).query(), exportMaxRows);

        String labelHeader = result.groupByField() != null ? result.groupByField() : "label";
        byte[] bytes = format == ExportFormat.CSV
                ? CsvWriter.write(labelHeader, result.points())
                : XlsxWriter.write(labelHeader, result.points());
        return new ExportFile(ExportFiles.fileName(widget.getWidgetName(), format), format, bytes);
    }

    private MetricQueryDto savedQuery(Long workspaceId, UUID dashboardId, UUID widgetId) {
        return WidgetMapper.toResponse(find(workspaceId, dashboardId, widgetId)).query();
    }

    /** Active widget of an ACTIVE dashboard of THIS workspace; anything else is 404. */
    private WidgetConfig find(Long workspaceId, UUID dashboardId, UUID widgetId) {
        dashboardService.find(workspaceId, dashboardId);
        return widgetRepository.findByIdAndWorkspaceIdAndDashboardId(widgetId, workspaceId, dashboardId)
                .orElseThrow(() -> ApiException.notFound("Widget " + widgetId + " not found"));
    }
}
