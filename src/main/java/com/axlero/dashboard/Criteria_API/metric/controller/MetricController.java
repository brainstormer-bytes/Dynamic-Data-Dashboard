package com.axlero.dashboard.Criteria_API.metric.controller;

import com.axlero.dashboard.Criteria_API.metric.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricResult;
import com.axlero.dashboard.Criteria_API.metric.service.WidgetDataService;
import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** POST /metrics/query: 60 requests per minute per user (RateLimitFilter); VIEWER and above. */
@RestController
@RequiredArgsConstructor
public class MetricController {

    private final WidgetDataService widgetDataService;

    @PostMapping("/api/v1/workspaces/{workspaceId}/metrics/query")
    public ResponseEntity<MetricResult> query(@AuthenticationPrincipal CustomUserDetails user,
                                              @PathVariable Long workspaceId,
                                              @Valid @RequestBody MetricQueryDto request) {
        return ResponseEntity.ok(widgetDataService.preview(user.getId(), workspaceId, request));
    }
}
