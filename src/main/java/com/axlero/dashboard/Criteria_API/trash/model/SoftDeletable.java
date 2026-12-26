package com.axlero.dashboard.Criteria_API.trash.model;

/** Entities with is_deleted / deleted_at. The audit listener needs the state the row had when it was loaded. */
public interface SoftDeletable {

    boolean isDeleted();

    /** The value of the deleted flag when this instance was loaded (false for a new instance). */
    boolean isDeletedWhenLoaded();

    void rememberDeletedState();
}
