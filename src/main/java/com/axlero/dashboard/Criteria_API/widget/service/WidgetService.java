package com.axlero.dashboard.Criteria_API.widget.service;

import com.axlero.dashboard.Criteria_API.dashboard.service.DashboardService;
import com.axlero.dashboard.Criteria_API.dataset.service.DatasetService;
import com.axlero.dashboard.Criteria_API.exception.ErrorResponse.FieldError;
import com.axlero.dashboard.Criteria_API.metric.dto.FilterDto;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.widget.dto.WidgetPosition;
import com.axlero.dashboard.Criteria_API.widget.dto.WidgetRequest;
import com.axlero.dashboard.Criteria_API.widget.dto.WidgetResponse;
import com.axlero.dashboard.Criteria_API.dashboard.entity.Dashboard;
import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import com.axlero.dashboard.Criteria_API.dataset.entity.DatasetColumn;
import com.axlero.dashboard.Criteria_API.widget.entity.WidgetConfig;
import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.dataset.repository.DatasetColumnRepository;
import com.axlero.dashboard.Criteria_API.dataset.repository.DatasetRepository;
import com.axlero.dashboard.Criteria_API.widget.repository.WidgetConfigRepository;
import com.axlero.dashboard.Criteria_API.dataset.validation.ColumnRule;
import com.axlero.dashboard.Criteria_API.metric.query.FiltersJson;
import com.axlero.dashboard.Criteria_API.metric.validation.WidgetQueryValidator;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccess;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Widgets (EDITOR). Saving a widget runs its query through WidgetQueryValidator against the dataset's own columns, and
 * stores the dataset's column names (not the client's text). Order of checks: permission, dashboard (404), query (400),
 * then the 20-widget limit (409, counted with COUNT(*) including widgets pending deletion, workspace row locked).
 */
@Service
public class WidgetService {

    public static final int MAX_WIDGETS_PER_DASHBOARD = 20;

    private final WidgetConfigRepository widgetRepository;
    private final DatasetRepository datasetRepository;
    private final DatasetColumnRepository columnRepository;
    private final DashboardService dashboardService;
    private final WorkspaceAccessService accessService;
    private final int maxFilters;
    private final int maxInValues;

    public WidgetService(WidgetConfigRepository widgetRepository, DatasetRepository datasetRepository,
                         DatasetColumnRepository columnRepository, DashboardService dashboardService,
                         WorkspaceAccessService accessService,
                         @Value("${app.query.max-filters:20}") int maxFilters,
                         @Value("${app.query.max-in-values:500}") int maxInValues) {
        this.widgetRepository = widgetRepository;
        this.datasetRepository = datasetRepository;
        this.columnRepository = columnRepository;
        this.dashboardService = dashboardService;
        this.accessService = accessService;
        this.maxFilters = maxFilters;
        this.maxInValues = maxInValues;
    }

    @Transactional
    public WidgetResponse create(Long callerId, Long workspaceId, UUID dashboardId, WidgetRequest request) {
        WorkspaceAccess access = accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.EDITOR);
        Dashboard dashboard = dashboardService.find(workspaceId, dashboardId);
        Resolved resolved = resolve(workspaceId, request);

        if (widgetRepository.countIncludingDeletedByDashboardId(dashboardId) >= MAX_WIDGETS_PER_DASHBOARD) {
            throw ApiException.conflict("A dashboard can have at most " + MAX_WIDGETS_PER_DASHBOARD
                    + " widgets (widgets pending deletion still count)");
        }
        WidgetConfig widget = new WidgetConfig();
        widget.setWorkspace(access.workspace());
        widget.setDashboard(dashboard);
        apply(widget, request, resolved);
        return WidgetMapper.toResponse(widgetRepository.saveAndFlush(widget));
    }

    @Transactional
    public WidgetResponse update(Long callerId, Long workspaceId, UUID dashboardId, UUID widgetId, WidgetRequest request) {
        accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.EDITOR);
        WidgetConfig widget = find(workspaceId, dashboardId, widgetId);
        apply(widget, request, resolve(workspaceId, request));
        widget.setUpdatedAt(Instant.now());
        return WidgetMapper.toResponse(widgetRepository.saveAndFlush(widget));
    }

    /** Soft delete; restorable by the ADMIN for 10 hours. */
    @Transactional
    public void delete(Long callerId, Long workspaceId, UUID dashboardId, UUID widgetId) {
        accessService.requireRoleForUpdate(workspaceId, callerId, WorkspaceRole.EDITOR);
        WidgetConfig widget = find(workspaceId, dashboardId, widgetId);
        widget.setDeleted(true);
        widget.setDeletedAt(Instant.now());
        widgetRepository.saveAndFlush(widget);
    }

    /** Active widget of an ACTIVE dashboard of THIS workspace; anything else is 404. */
    private WidgetConfig find(Long workspaceId, UUID dashboardId, UUID widgetId) {
        dashboardService.find(workspaceId, dashboardId);
        return widgetRepository.findByIdAndWorkspaceIdAndDashboardId(widgetId, workspaceId, dashboardId)
                .orElseThrow(() -> ApiException.notFound("Widget " + widgetId + " not found"));
    }

    // ------------------------------------------------------------ validation against the dataset

    private record Resolved(Dataset dataset, String metric, String groupBy, List<FilterDto> filters) {
    }

    private Resolved resolve(Long workspaceId, WidgetRequest request) {
        MetricQueryDto query = request.query();
        Dataset dataset = datasetRepository.findByWorkspaceIdAndDatasetKey(workspaceId, query.datasetKey())
                .orElseThrow(() -> ApiException.invalidField("query.datasetKey", "datasetKey is not a dataset of this workspace"));

        Map<String, DatasetColumn> columns = new LinkedHashMap<>();
        Map<String, ColumnRule> rules = new LinkedHashMap<>();
        for (DatasetColumn column : columnRepository.findByDatasetId(dataset.getId())) {
            columns.put(column.getColumnName(), column);
            rules.put(column.getColumnName(), new ColumnRule(DataType.valueOf(column.getDataType()), column.isGroupable(),
                    column.isFilterable(), DatasetService.parseAggregations(column.getAllowedAggregations())));
        }

        List<FieldError> errors = WidgetQueryValidator.validate(query, rules, maxFilters, maxInValues);
        if (!errors.isEmpty()) {
            throw ApiException.validationFailed(errors);
        }

        // everything below is stored under the dataset's own column names
        String metric = columns.get(query.metricField()).getColumnName();
        boolean grouped = query.groupByField() != null && !query.groupByField().isBlank();
        String groupBy = grouped ? columns.get(query.groupByField()).getColumnName() : null;
        List<FilterDto> filters = new ArrayList<>();
        if (query.filters() != null) {
            for (FilterDto filter : query.filters()) {
                filters.add(new FilterDto(columns.get(filter.field()).getColumnName(), filter.operator(), filter.value()));
            }
        }
        return new Resolved(dataset, metric, groupBy, filters);
    }

    private static void apply(WidgetConfig widget, WidgetRequest request, Resolved resolved) {
        MetricQueryDto query = request.query();
        widget.setWidgetName(request.title());
        widget.setChartType(request.chartType().name());
        widget.setDataset(resolved.dataset());
        widget.setMetricColumnKey(resolved.metric());
        widget.setAggregation(query.aggregation().name());
        widget.setGroupByColumnKey(resolved.groupBy());
        widget.setDateBucket(query.dateBucket() == null ? null : query.dateBucket().name());
        widget.setFiltersJson(FiltersJson.write(resolved.filters()));
        WidgetPosition position = request.position();
        widget.setPositionX(position == null ? null : position.x());
        widget.setPositionY(position == null ? null : position.y());
        widget.setPositionW(position == null ? null : position.w());
        widget.setPositionH(position == null ? null : position.h());
    }
}
