package com.axlero.dashboard.Criteria_API.widget.dto;

import com.axlero.dashboard.Criteria_API.metric.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.widget.enums.ChartType;

import java.util.UUID;

/** Contract: openapi WidgetResponse. */
public record WidgetResponse(UUID id, UUID dashboardId, String title, ChartType chartType,
                             WidgetPosition position, MetricQueryDto query) {
}
