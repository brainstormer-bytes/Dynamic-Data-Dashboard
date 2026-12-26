package com.axlero.dashboard.Criteria_API.dataset.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Contract: openapi DatasetCreateRequest. The key pattern and every column key are checked in DatasetRequestValidator. */
public record DatasetCreateRequest(
        @NotBlank(message = "key is required")
        @Size(max = 100, message = "key must be at most 100 characters")
        String key,
        @NotBlank(message = "label is required")
        @Size(max = 150, message = "label must be at most 150 characters")
        String label,
        @NotNull(message = "columns is required")
        @Size(min = 1, max = 20, message = "columns must contain 1 to 20 entries")
        List<@Valid @NotNull ColumnMetadata> columns) {
}
