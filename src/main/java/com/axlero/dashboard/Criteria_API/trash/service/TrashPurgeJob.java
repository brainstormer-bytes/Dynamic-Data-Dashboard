package com.axlero.dashboard.Criteria_API.trash.service;

import com.axlero.dashboard.Criteria_API.dashboard.repository.DashboardRepository;
import com.axlero.dashboard.Criteria_API.widget.repository.WidgetConfigRepository;
import com.axlero.dashboard.Criteria_API.workspace.repository.WorkspaceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Permanently deletes soft-deleted widgets, dashboards, and workspaces past the 10-hour restore window.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TrashPurgeJob {

    private final WidgetConfigRepository widgetConfigRepository;
    private final DashboardRepository dashboardRepository;
    private final WorkspaceRepository workspaceRepository;

    @Scheduled(cron = "${app.trash.purge-cron:0 0 * * * *}")
    @Transactional
    public void purgeExpired() {
        Instant cutoff = SoftDeletePolicy.cutoff();
        int widgets = widgetConfigRepository.purgeExpired(cutoff);
        int dashboards = dashboardRepository.purgeExpired(cutoff);
        int workspaces = workspaceRepository.purgeExpired(cutoff);
        if (widgets + dashboards + workspaces > 0) {
            log.info("Trash purge completed: widgets={}, dashboards={}, workspaces={}",
                    widgets, dashboards, workspaces);
        }
    }
}
