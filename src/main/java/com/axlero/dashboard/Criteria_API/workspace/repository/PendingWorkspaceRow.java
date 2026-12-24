package com.axlero.dashboard.Criteria_API.workspace.repository;

/** Native-query projection for GET /workspaces?deleted=true (soft-deleted rows are invisible to JPQL). */
public interface PendingWorkspaceRow {
    Long getId();

    String getName();
}
