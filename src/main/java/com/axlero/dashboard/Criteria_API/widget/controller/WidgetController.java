package com.axlero.dashboard.Criteria_API.widget.controller;

import com.axlero.dashboard.Criteria_API.widget.dto.WidgetRequest;
import com.axlero.dashboard.Criteria_API.widget.dto.WidgetResponse;
import com.axlero.dashboard.Criteria_API.widget.service.WidgetService;
import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/dashboards/{dashboardId}/widgets")
@RequiredArgsConstructor
public class WidgetController {

    private final WidgetService widgetService;

    @PostMapping
    public ResponseEntity<WidgetResponse> create(@AuthenticationPrincipal CustomUserDetails user,
                                                 @PathVariable Long workspaceId, @PathVariable UUID dashboardId,
                                                 @Valid @RequestBody WidgetRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(widgetService.create(user.getId(), workspaceId, dashboardId, request));
    }

    @PutMapping("/{widgetId}")
    public ResponseEntity<WidgetResponse> update(@AuthenticationPrincipal CustomUserDetails user,
                                                 @PathVariable Long workspaceId, @PathVariable UUID dashboardId,
                                                 @PathVariable UUID widgetId, @Valid @RequestBody WidgetRequest request) {
        return ResponseEntity.ok(widgetService.update(user.getId(), workspaceId, dashboardId, widgetId, request));
    }

    @DeleteMapping("/{widgetId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal CustomUserDetails user,
                                       @PathVariable Long workspaceId, @PathVariable UUID dashboardId,
                                       @PathVariable UUID widgetId) {
        widgetService.delete(user.getId(), workspaceId, dashboardId, widgetId);
        return ResponseEntity.noContent().build();
    }
}
