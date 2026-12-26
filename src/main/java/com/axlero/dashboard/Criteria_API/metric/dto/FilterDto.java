package com.axlero.dashboard.Criteria_API.metric.dto;

import com.axlero.dashboard.Criteria_API.metric.enums.FilterOperator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Contract: openapi Filter. value is a single String/Number, or a List for IN; its type and the operator are checked
 * against the column in WidgetQueryValidator (a filter is never executed before that).
 */
public record FilterDto(
        @NotBlank(message = "field is required")
        @Size(max = 150, message = "field must be at most 150 characters")
        String field,
        @NotNull(message = "operator is required")
        FilterOperator operator,
        @NotNull(message = "value is required")
        Object value) {
}
