package com.axlero.dashboard.Criteria_API.audit.listener;

import com.axlero.dashboard.Criteria_API.dashboard.entity.Dashboard;
import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import com.axlero.dashboard.Criteria_API.trash.model.SoftDeletable;
import com.axlero.dashboard.Criteria_API.widget.entity.WidgetConfig;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import com.axlero.dashboard.Criteria_API.workspace.member.entity.WorkspaceMember;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

/**
 * JPA entity listener (@EntityListeners on Workspace, Dashboard, WidgetConfig, WorkspaceMember, Dataset).
 * Actions: CREATE, UPDATE, DELETE (a soft delete, or removing a member), RESTORE (a soft-deleted row came back) and
 * CONFIRM_DELETE (a row that was pending deletion is removed for good). Soft-delete state changes are recognised by
 * comparing the entity's deleted flag with the value it had when it was loaded.
 *
 * Callbacks run during flush, inside the transaction. They only INSERT an audit row through {@link AuditWriter}
 * (JDBC), never through the EntityManager. Native statements are invisible here; see AuditWriter for who covers them.
 */
public class AuditEntityListener {

    @PostPersist
    public void afterCreate(Object entity) {
        write(entity, "CREATE");
    }

    @PostUpdate
    public void afterUpdate(Object entity) {
        String action = "UPDATE";
        if (entity instanceof SoftDeletable soft) {
            if (soft.isDeleted() && !soft.isDeletedWhenLoaded()) {
                action = "DELETE";
            } else if (!soft.isDeleted() && soft.isDeletedWhenLoaded()) {
                action = "RESTORE";
            }
            soft.rememberDeletedState();   // later updates in the same session compare against the new state
        }
        write(entity, action);
    }

    @PostRemove
    public void afterRemove(Object entity) {
        boolean pendingBefore = entity instanceof SoftDeletable soft && soft.isDeleted();
        write(entity, pendingBefore ? "CONFIRM_DELETE" : "DELETE");
    }

    private void write(Object entity, String action) {
        AuditWriter writer = AuditWriter.current();
        if (writer == null) {
            return;   // no Spring context (plain unit test of an entity)
        }
        if (entity instanceof Workspace w) {
            writer.record(action, "WORKSPACE", String.valueOf(w.getId()), w.getId());
        } else if (entity instanceof Dashboard d) {
            writer.record(action, "DASHBOARD", String.valueOf(d.getId()), d.getWorkspace().getId());
        } else if (entity instanceof WidgetConfig w) {
            writer.record(action, "WIDGET", String.valueOf(w.getId()), w.getWorkspace().getId());
        } else if (entity instanceof WorkspaceMember m) {
            // entityId = the member's USER id: "who was added, changed or removed"
            writer.record(action, "MEMBER", String.valueOf(m.getUser().getId()), m.getWorkspace().getId());
        } else if (entity instanceof Dataset d) {
            writer.record(action, "DATASET", String.valueOf(d.getId()), d.getWorkspace().getId());
        }
    }
}
