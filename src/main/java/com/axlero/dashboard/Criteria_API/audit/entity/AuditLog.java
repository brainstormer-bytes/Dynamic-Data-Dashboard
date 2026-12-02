package com.axlero.dashboard.Criteria_API.audit.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;
import java.time.Instant;

/**
 * R13: WORKSPACES 1 : M AUDIT_LOGS. Append-only history (@Immutable: Hibernate never issues an UPDATE).
 * workspaceId is a plain column, not an association, on purpose: the FK is ON DELETE SET NULL, so it becomes
 * null after a permanent delete, and a soft-deleted workspace (hidden by @SQLRestriction) must not break a read.
 * userId has no foreign key (history must outlive users). entityId is text because ids are BIGINT or UUID.
 */
@Entity
@Table(name = "audit_logs")
@Immutable
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "workspace_id")
    private Long workspaceId;

    @Column(nullable = false, length = 30)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id", nullable = false, length = 36)
    private String entityId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}