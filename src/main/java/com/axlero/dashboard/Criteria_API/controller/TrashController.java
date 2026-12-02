package com.axlero.dashboard.Criteria_API.controller;

import com.axlero.dashboard.Criteria_API.dto.TrashResponse;
import com.axlero.dashboard.Criteria_API.service.TrashService;
import com.axlero.dashboard.Criteria_API.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Trash of a workspace (ADMIN only). The workspace's own restore / confirm-delete live in WorkspaceController. */
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
@RequiredArgsConstructor
public class TrashController {

    private final TrashService trashService;

    @GetMapping("/trash")
    public ResponseEntity<TrashResponse> list(@AuthenticationPrincipal CustomUserDetails user,
                                              @PathVariable Long workspaceId) {
        return ResponseEntity.ok(trashService.list(user.getId(), workspaceId));
    }

    @PostMapping("/dashboards/{dashboardId}/restore")
    public ResponseEntity<Void> restoreDashboard(@AuthenticationPrincipal CustomUserDetails user,
                                                 @PathVariable Long workspaceId, @PathVariable UUID dashboardId) {
        trashService.restoreDashboard(user.getId(), workspaceId, dashboardId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/dashboards/{dashboardId}/confirm-delete")
    public ResponseEntity<Void> confirmDeleteDashboard(@AuthenticationPrincipal CustomUserDetails user,
                                                       @PathVariable Long workspaceId, @PathVariable UUID dashboardId) {
        trashService.confirmDeleteDashboard(user.getId(), workspaceId, dashboardId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/dashboards/{dashboardId}/widgets/{widgetId}/restore")
    public ResponseEntity<Void> restoreWidget(@AuthenticationPrincipal CustomUserDetails user,
                                              @PathVariable Long workspaceId, @PathVariable UUID dashboardId,
                                              @PathVariable UUID widgetId) {
        trashService.restoreWidget(user.getId(), workspaceId, dashboardId, widgetId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/dashboards/{dashboardId}/widgets/{widgetId}/confirm-delete")
    public ResponseEntity<Void> confirmDeleteWidget(@AuthenticationPrincipal CustomUserDetails user,
                                                    @PathVariable Long workspaceId, @PathVariable UUID dashboardId,
                                                    @PathVariable UUID widgetId) {
        trashService.confirmDeleteWidget(user.getId(), workspaceId, dashboardId, widgetId);
        return ResponseEntity.noContent().build();
    }
}
