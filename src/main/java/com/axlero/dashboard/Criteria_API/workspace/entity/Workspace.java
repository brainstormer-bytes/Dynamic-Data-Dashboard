package com.axlero.dashboard.Criteria_API.workspace.entity;

import com.axlero.dashboard.Criteria_API.audit.listener.AuditEntityListener;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.trash.model.SoftDeletable;
import jakarta.persistence.*;
import org.hibernate.annotations.SQLRestriction;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "workspaces")
@SQLRestriction("is_deleted = false")
@EntityListeners(AuditEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
public class Workspace implements SoftDeletable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // R1: USERS 1 : M WORKSPACES
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    // never changes (audit trail): updatable = false here, and V4 adds a trigger so the database refuses it too
    @JoinColumn(name = "created_by_user_id", nullable = false, updatable = false)
    private User createdBy;

    @Column(nullable = false)
    private String name;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    // Soft delete: normal queries never see a row with is_deleted = true (@SQLRestriction). The ADMIN restores or
    // confirms within 10 hours, then the purge job deletes it for good. Only native queries can see these rows.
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
}
