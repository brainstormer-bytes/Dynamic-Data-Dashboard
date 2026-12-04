package com.axlero.dashboard.Criteria_API.dashboard.dto;

import java.util.UUID;

/** Contract: openapi DashboardSummary. updatedAt is ISO-8601 UTC text. */
public record DashboardSummary(UUID id, Long workspaceId, String name, String description, long widgetCount, String updatedAt) {
}
