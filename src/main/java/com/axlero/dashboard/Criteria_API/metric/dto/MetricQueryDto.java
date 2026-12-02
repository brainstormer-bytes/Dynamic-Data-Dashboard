package com.axlero.dashboard.Criteria_API.metric.dto;

import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.metric.enums.DateBucket;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Contract: openapi MetricQuery (the saved query of a widget). */
public record MetricQueryDto(
        @NotBlank(message = "datasetKey is required")
        @Size(max = 100, message = "datasetKey must be at most 100 characters")
        String datasetKey,
        @NotBlank(message = "metricField is required")
        @Size(max = 150, message = "metricField must be at most 150 characters")
        String metricField,
        @NotNull(message = "aggregation is required")
        Aggregation aggregation,
        @Size(max = 150, message = "groupByField must be at most 150 characters")
        String groupByField,
        DateBucket dateBucket,
        List<@Valid @NotNull FilterDto> filters) {
}
