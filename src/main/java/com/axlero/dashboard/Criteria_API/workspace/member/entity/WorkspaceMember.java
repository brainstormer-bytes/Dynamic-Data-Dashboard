package com.axlero.dashboard.Criteria_API.workspace.member.entity;

import com.axlero.dashboard.Criteria_API.audit.listener.AuditEntityListener;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Junction table between users and workspaces. */
@Entity
@Table(name = "workspace_members")
@EntityListeners(AuditEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
public class WorkspaceMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // R3: WORKSPACES 1 : M WORKSPACE_MEMBERS
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    // R2: USERS 1 : M WORKSPACE_MEMBERS
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private WorkspaceRole role;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt = Instant.now();
}
