package com.axlero.dashboard.Criteria_API.dataset.dto;

/** Result of POST /api/v1/workspaces/{workspaceId}/datasets/{datasetKey}/records/import. */
public record ImportResult(String datasetKey, int rowsImported) {
}
