package com.axlero.dashboard.Criteria_API.widget.dto;

import com.axlero.dashboard.Criteria_API.metric.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.widget.enums.ChartType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Contract: openapi WidgetRequest. The query is checked against the dataset in WidgetService before anything is saved. */
public record WidgetRequest(
        @NotBlank(message = "title is required")
        @Size(max = 100, message = "title must be at most 100 characters")
        String title,
        @NotNull(message = "chartType is required")
        ChartType chartType,
        @Valid
        WidgetPosition position,
        @NotNull(message = "query is required")
        @Valid
        MetricQueryDto query) {

    public WidgetRequest {
        title = title == null ? null : title.trim();
    }
}
