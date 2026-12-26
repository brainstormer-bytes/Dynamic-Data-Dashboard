package com.axlero.dashboard.Criteria_API.demo;

import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.workspace.entity.Workspace;
import com.axlero.dashboard.Criteria_API.workspace.member.entity.WorkspaceMember;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.workspace.member.repository.WorkspaceMemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Active only under sample-client / sample-test profiles. Attaches newly registered users
 * to the demo workspace as VIEWER so they immediately see the sample Sales Overview dashboard.
 */
@Service
@Profile({"sample-client", "sample-test"})
@RequiredArgsConstructor
@Slf4j
public class DemoAccountService {

    private static final String DEMO_WORKSPACE_NAME = "Axlero Demo Workspace";
    private static final String DEMO_OWNER_EMAIL = "demo.owner@axlero.demo";

    private final JdbcTemplate jdbcTemplate;
    private final WorkspaceMemberRepository memberRepository;

    @Transactional
    public void attachToDemoWorkspaceIfPresent(User user) {
        List<Long> ids = jdbcTemplate.query(
                """
                SELECT w.id
                FROM workspaces w
                JOIN users u ON u.id = w.created_by_user_id
                WHERE w.name = ? AND u.email = ? AND w.is_deleted = FALSE
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getLong("id"),
                DEMO_WORKSPACE_NAME,
                DEMO_OWNER_EMAIL
        );
        if (ids.isEmpty()) {
            return;
        }
        Long workspaceId = ids.getFirst();
        if (memberRepository.findByWorkspaceIdAndUserId(workspaceId, user.getId()).isPresent()) {
            return;
        }
        Workspace ws = new Workspace();
        ws.setId(workspaceId);
        WorkspaceMember member = new WorkspaceMember();
        member.setWorkspace(ws);
        member.setUser(user);
        member.setRole(WorkspaceRole.VIEWER);
        memberRepository.save(member);
        log.info("Attached user {} to demo workspace {} as VIEWER", user.getEmail(), workspaceId);
    }
}
