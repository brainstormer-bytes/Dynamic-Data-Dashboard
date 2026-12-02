package com.axlero.dashboard.Criteria_API.security.admin;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Who is PLATFORM_ADMIN. The role is not stored in the database (openapi: Role), so it comes from configuration:
 * app.security.platform-admin-user-ids (env APP_SECURITY_PLATFORM_ADMIN_USER_IDS), a comma-separated list of USER IDS.
 * Ids, not e-mail addresses: registration does not verify e-mail ownership, so anyone could register an admin's address
 * first, but nobody can claim an id. Empty by default, so nobody is a platform admin until you set it.
 * It only opens GET /audit-logs; it grants nothing inside a workspace.
 */
@Component
public class PlatformAdmins {

    private final Set<Long> userIds;

    public PlatformAdmins(@Value("${app.security.platform-admin-user-ids:}") List<Long> userIds) {
        this.userIds = Set.copyOf(userIds);
    }

    public boolean isPlatformAdmin(Long userId) {
        return userId != null && userIds.contains(userId);
    }
}
