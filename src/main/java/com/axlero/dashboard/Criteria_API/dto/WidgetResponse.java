package com.axlero.dashboard.Criteria_API.dto;

import com.axlero.dashboard.Criteria_API.enums.ChartType;

import java.util.UUID;

/** Contract: openapi WidgetResponse. */
public record WidgetResponse(UUID id, UUID dashboardId, String title, ChartType chartType,
                             WidgetPosition position, MetricQueryDto query) {
}
