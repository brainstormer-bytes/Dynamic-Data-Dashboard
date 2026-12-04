package com.axlero.dashboard.Criteria_API.security.enums;

/**
 * Platform-level role (openapi 2.5.0: Role). It is NOT stored in the database and is not used for workspace
 * permissions; those come from WorkspaceMember.role (WorkspaceRole). Every account is USER for now.
 *
 * PLATFORM_ADMIN (renamed from ADMIN in 2.4, so it cannot be mistaken for the workspace ADMIN) will only read the
 * audit log (GET /audit-logs). It NEVER bypasses a workspace check: WorkspaceAccessService must decide from the
 * workspace membership alone and must not look at this role.
 */
public enum Role {
    USER,
    PLATFORM_ADMIN
}