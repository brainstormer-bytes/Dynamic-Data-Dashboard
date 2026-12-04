package com.axlero.dashboard.Criteria_API.dashboard.dto;

import com.axlero.dashboard.Criteria_API.widget.dto.WidgetResponse;

import java.util.List;
import java.util.UUID;

/** Contract: openapi DashboardResponse. */
public record DashboardResponse(UUID id, Long workspaceId, String name, String description,
                                List<WidgetResponse> widgets, String createdAt, String updatedAt) {
}
