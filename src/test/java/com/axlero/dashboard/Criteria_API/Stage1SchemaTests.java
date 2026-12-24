package com.axlero.dashboard.Criteria_API;

import com.axlero.dashboard.Criteria_API.audit.entity.AuditLog;
import com.axlero.dashboard.Criteria_API.dashboard.entity.Dashboard;
import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.widget.entity.WidgetConfig;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import com.axlero.dashboard.Criteria_API.workspace.member.entity.WorkspaceMember;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.audit.repository.AuditLogRepository;
import com.axlero.dashboard.Criteria_API.dashboard.repository.DashboardRepository;
import com.axlero.dashboard.Criteria_API.widget.repository.WidgetConfigRepository;
import com.axlero.dashboard.Criteria_API.workspace.repository.WorkspaceRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stage 1 checks against the real test Postgres (TEST_DB_URL/USER/PASSWORD), V1 + V2 + V3 applied by Flyway.
 * Loading the context already proves that Hibernate's ddl-auto=validate accepts the V3 schema (UUID ids,
 * timestamptz, new columns and tables). Every test rolls back, so the test database stays clean.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class Stage1SchemaTests {

    @PersistenceContext
    EntityManager em;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    WorkspaceRepository workspaces;
    @Autowired
    DashboardRepository dashboards;
    @Autowired
    WidgetConfigRepository widgets;
    @Autowired
    AuditLogRepository auditLogs;

    private User newUser(String email) {
        User u = new User();
        u.setEmail(email);
        u.setDisplayName("Stage1 " + email);
        u.setPassword("not-a-real-hash");
        em.persist(u);
        return u;
    }

    private Workspace newWorkspace(User owner, String name) {
        Workspace w = new Workspace();
        w.setCreatedBy(owner);
        w.setName(name);
        em.persist(w);
        return w;
    }

    private Dashboard newDashboard(Workspace w, User owner, String name) {
        Dashboard d = new Dashboard();
        d.setWorkspace(w);
        d.setCreatedBy(owner);
        d.setName(name);
        return dashboards.saveAndFlush(d);
    }

    @Test
    void dashboardAndWidgetIdsAreUuidsAndTimesAreInstants() {
        User u = newUser("stage1.uuid@test.local");
        Workspace w = newWorkspace(u, "ws-uuid");
        Dataset ds = new Dataset();
        ds.setWorkspace(w);
        ds.setDatasetKey("stage1");
        ds.setName("Stage1");
        em.persist(ds);

        Dashboard d = newDashboard(w, u, "dash-uuid");
        assertNotNull(d.getId());
        WidgetConfig wc = new WidgetConfig();
        wc.setDashboard(d);
        wc.setWorkspace(w);
        wc.setDataset(ds);
        wc.setWidgetName("w");
        wc.setChartType("LINE");
        wc.setMetricColumnKey("amount");
        wc.setAggregation("SUM");
        wc.setGroupByColumnKey("saleDate");
        wc.setDateBucket("MONTH");
        wc = widgets.saveAndFlush(wc);

        UUID widgetId = wc.getId();
        assertNotNull(widgetId);
        em.clear();
        WidgetConfig reloaded = widgets.findById(widgetId).orElseThrow();
        assertEquals("MONTH", reloaded.getDateBucket());
        assertTrue(reloaded.getCreatedAt().isBefore(Instant.now().plusSeconds(5)));
    }

    @Test
    void softDeletedRowsAreHiddenFromJpaButStillCountedNatively() {
        User u = newUser("stage1.soft@test.local");
        Workspace w = newWorkspace(u, "ws-soft");
        Dashboard d = newDashboard(w, u, "dash-soft");
        UUID id = d.getId();

        assertEquals(1, dashboards.countIncludingDeletedByWorkspaceId(w.getId()));

        d.setDeleted(true);
        d.setDeletedAt(Instant.now());
        dashboards.saveAndFlush(d);
        em.clear();

        assertTrue(dashboards.findById(id).isEmpty(), "@SQLRestriction must hide the soft-deleted dashboard");
        assertEquals(1, dashboards.countIncludingDeletedByWorkspaceId(w.getId()),
                "soft-deleted rows still count toward the quota");
    }

    @Test
    void softDeletedWorkspaceIsHiddenButCountedForTheOwnerQuota() {
        User u = newUser("stage1.quota@test.local");
        Workspace w = newWorkspace(u, "ws-quota");
        Long wid = w.getId();
        em.flush();
        w.setDeleted(true);
        w.setDeletedAt(Instant.now());
        em.flush();
        em.clear();

        assertTrue(workspaces.findById(wid).isEmpty());
        assertEquals(1, workspaces.countIncludingDeletedByCreatedByUserId(u.getId()));
    }

    @Test
    void secondAdminInTheSameWorkspaceIsRejectedByTheDatabase() {
        User a = newUser("stage1.admin1@test.local");
        User b = newUser("stage1.admin2@test.local");
        Workspace w = newWorkspace(a, "ws-admin");

        WorkspaceMember first = new WorkspaceMember();
        first.setWorkspace(w);
        first.setUser(a);
        first.setRole(WorkspaceRole.ADMIN);
        em.persist(first);
        em.flush();

        WorkspaceMember second = new WorkspaceMember();
        second.setWorkspace(w);
        second.setUser(b);
        second.setRole(WorkspaceRole.ADMIN);
        assertThrows(Exception.class, () -> {
            em.persist(second);
            em.flush();   // uq_workspace_one_admin fires here
        });
    }

    @Test
    void passwordResetTokenMustBeA64CharLowercaseHexHash() {
        User u = newUser("stage1.reset@test.local");
        em.flush();
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into password_reset_tokens (user_id, token_hash) values (?, ?)", u.getId(), "raw-token-value"));
    }

    @Test
    void auditLogSurvivesPermanentWorkspaceDelete() {
        User u = newUser("stage1.audit@test.local");
        Workspace w = newWorkspace(u, "ws-audit");
        em.flush();

        AuditLog log = new AuditLog();
        log.setUserId(u.getId());
        log.setWorkspaceId(w.getId());
        log.setAction("DELETE");
        log.setEntityType("WORKSPACE");
        log.setEntityId(String.valueOf(w.getId()));
        auditLogs.saveAndFlush(log);

        jdbc.update("delete from workspaces where id = ?", w.getId());   // permanent delete, bypasses the entity
        Long stillThere = jdbc.queryForObject(
                "select count(*) from audit_logs where id = ? and workspace_id is null", Long.class, log.getId());
        assertEquals(1L, stillThere);
    }
}