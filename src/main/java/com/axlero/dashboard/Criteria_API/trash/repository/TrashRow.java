package com.axlero.dashboard.Criteria_API.trash.repository;

/**
 * Native-query projection for the trash. Aliases are quoted camelCase in the SQL on purpose. Ids and times are selected
 * as text / epoch milliseconds so no driver-specific type mapping is involved.
 */
public interface TrashRow {

    String getId();

    String getName();

    /** Only set for widgets: the dashboard they belong to (needed for the restore URL). */
    String getDashboardId();

    Long getDeletedAtMillis();
}
