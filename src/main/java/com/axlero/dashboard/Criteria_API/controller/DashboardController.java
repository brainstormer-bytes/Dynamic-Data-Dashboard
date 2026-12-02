package com.axlero.dashboard.Criteria_API.controller;

import com.axlero.dashboard.Criteria_API.dto.DashboardRequest;
import com.axlero.dashboard.Criteria_API.dto.DashboardResponse;
import com.axlero.dashboard.Criteria_API.dto.DashboardSummary;
import com.axlero.dashboard.Criteria_API.dto.PageResponse;
import com.axlero.dashboard.Criteria_API.service.DashboardService;
import com.axlero.dashboard.Criteria_API.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/dashboards")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping
    public ResponseEntity<PageResponse<DashboardSummary>> list(@AuthenticationPrincipal CustomUserDetails user,
                                                               @PathVariable Long workspaceId,
                                                               @RequestParam(defaultValue = "0") int page,
                                                               @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(dashboardService.list(user.getId(), workspaceId, page, size));
    }

    @PostMapping
    public ResponseEntity<DashboardResponse> create(@AuthenticationPrincipal CustomUserDetails user,
                                                    @PathVariable Long workspaceId,
                                                    @Valid @RequestBody DashboardRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(dashboardService.create(user.getId(), workspaceId, request));
    }

    @GetMapping("/{dashboardId}")
    public ResponseEntity<DashboardResponse> get(@AuthenticationPrincipal CustomUserDetails user,
                                                 @PathVariable Long workspaceId, @PathVariable UUID dashboardId) {
        return ResponseEntity.ok(dashboardService.get(user.getId(), workspaceId, dashboardId));
    }

    @PutMapping("/{dashboardId}")
    public ResponseEntity<DashboardResponse> update(@AuthenticationPrincipal CustomUserDetails user,
                                                    @PathVariable Long workspaceId, @PathVariable UUID dashboardId,
                                                    @Valid @RequestBody DashboardRequest request) {
        return ResponseEntity.ok(dashboardService.update(user.getId(), workspaceId, dashboardId, request));
    }

    @DeleteMapping("/{dashboardId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal CustomUserDetails user,
                                       @PathVariable Long workspaceId, @PathVariable UUID dashboardId) {
        dashboardService.delete(user.getId(), workspaceId, dashboardId);
        return ResponseEntity.noContent().build();
    }
}
