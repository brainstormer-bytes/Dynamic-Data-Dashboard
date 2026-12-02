package com.axlero.dashboard.Criteria_API.dashboard.entity;

import com.axlero.dashboard.Criteria_API.audit.listener.AuditEntityListener;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.trash.model.SoftDeletable;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import jakarta.persistence.*;
import org.hibernate.annotations.SQLRestriction;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dashboards")
@SQLRestriction("is_deleted = false")
@EntityListeners(AuditEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
public class Dashboard implements SoftDeletable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // R6: WORKSPACES 1 : M DASHBOARDS
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    // R7: USERS 1 : M DASHBOARDS
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    // never changes (audit trail): updatable = false here, and V4 adds a trigger so the database refuses it too
    @JoinColumn(name = "created_by_user_id", nullable = false, updatable = false)
    private User createdBy;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    // Soft delete, see Workspace.
    @Column(name = "is_deleted", nullable = false)
    private boolean deleted = false;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** Not a column: the deleted flag as loaded, so the audit listener can tell DELETE / RESTORE from UPDATE. */
    @Transient
    private boolean deletedWhenLoaded;

    @PostLoad
    @Override
    public void rememberDeletedState() {
        this.deletedWhenLoaded = this.deleted;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
