package com.axlero.dashboard.Criteria_API.audit.listener;

import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.sql.Types;

/**
 * The only writer of AUDIT_LOGS. It INSERTs with plain JDBC on the current transaction's connection, so an audit row
 * commits or rolls back together with the change it describes, and writing it never touches the JPA persistence
 * context (JPA forbids that inside lifecycle callbacks). Rows are append-only; V5 makes the database enforce it.
 *
 * Two callers: {@link AuditEntityListener} (create / update / soft-delete / remove, seen as JPA callbacks) and the
 * services for what JPA cannot see because it happens in a native statement (restore, confirm-delete, ownership transfer).
 * The acting user comes from the security context (null for system work such as a future purge job).
 */
@Component
public class AuditWriter {

    // JPA instantiates entity listeners itself, outside Spring, so the listener finds the writer through this holder.
    private static volatile AuditWriter instance;

    private final JdbcTemplate jdbc;

    public AuditWriter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void register() {
        instance = this;
    }

    @PreDestroy
    void unregister() {
        if (instance == this) {
            instance = null;
        }
    }

    public static AuditWriter current() {
        return instance;
    }

    /** entityId is text because ids are BIGINT or UUID. workspaceId may be null (platform-level event). */
    public void record(String action, String entityType, String entityId, Long workspaceId) {
        jdbc.update("insert into audit_logs (user_id, workspace_id, action, entity_type, entity_id) values (?, ?, ?, ?, ?)",
                new Object[]{currentUserId(), workspaceId, action, entityType, entityId},
                new int[]{Types.BIGINT, Types.BIGINT, Types.VARCHAR, Types.VARCHAR, Types.VARCHAR});
    }

    static Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details) {
            return details.getId();
        }
        return null;
    }
}
