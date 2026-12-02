package com.axlero.dashboard.Criteria_API.dto;

import java.util.List;

/** Contract: openapi DatasetResponse. */
public record DatasetResponse(String key, String label, List<ColumnMetadata> columns) {
}
