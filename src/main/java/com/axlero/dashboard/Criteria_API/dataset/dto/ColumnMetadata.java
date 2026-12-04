package com.axlero.dashboard.Criteria_API.dataset.dto;

import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Contract: openapi ColumnMetadata (request and response). The semantic checks are in DatasetRequestValidator. */
public record ColumnMetadata(
        @NotBlank(message = "key is required")
        @Size(max = 150, message = "key must be at most 150 characters")
        String key,
        @NotBlank(message = "label is required")
        @Size(max = 150, message = "label must be at most 150 characters")
        String label,
        @NotNull(message = "dataType is required")
        DataType dataType,
        @NotNull(message = "groupable is required")
        Boolean groupable,
        @NotNull(message = "filterable is required")
        Boolean filterable,
        @NotNull(message = "allowedAggregations is required")
        List<Aggregation> allowedAggregations) {
}
