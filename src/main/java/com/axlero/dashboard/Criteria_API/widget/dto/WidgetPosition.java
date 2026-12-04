package com.axlero.dashboard.Criteria_API.widget.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Contract: openapi WidgetPosition (grid placement, every part optional). */
public record WidgetPosition(
        @Min(value = 0, message = "x must be 0 or greater") @Max(value = 1000, message = "x must be at most 1000") Integer x,
        @Min(value = 0, message = "y must be 0 or greater") @Max(value = 1000, message = "y must be at most 1000") Integer y,
        @Min(value = 1, message = "w must be 1 or greater") @Max(value = 1000, message = "w must be at most 1000") Integer w,
        @Min(value = 1, message = "h must be 1 or greater") @Max(value = 1000, message = "h must be at most 1000") Integer h) {
}
