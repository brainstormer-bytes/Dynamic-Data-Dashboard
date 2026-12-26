package com.axlero.dashboard.Criteria_API.metric.controller;

import com.axlero.dashboard.Criteria_API.metric.dto.MetricResult;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.export.enums.ExportFormat;
import com.axlero.dashboard.Criteria_API.metric.service.WidgetDataService;
import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/dashboards/{dashboardId}/widgets/{widgetId}")
@RequiredArgsConstructor
public class WidgetDataController {

    private final WidgetDataService widgetDataService;

    @GetMapping("/data")
    public ResponseEntity<MetricResult> data(@AuthenticationPrincipal CustomUserDetails user,
                                             @PathVariable Long workspaceId, @PathVariable UUID dashboardId,
                                             @PathVariable UUID widgetId) {
        return ResponseEntity.ok(widgetDataService.data(user.getId(), workspaceId, dashboardId, widgetId));
    }

    /** EDITOR and ADMIN only. format must be exactly CSV or XLSX. */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal CustomUserDetails user,
                                         @PathVariable Long workspaceId, @PathVariable UUID dashboardId,
                                         @PathVariable UUID widgetId, @RequestParam(required = false) String format) {
        ExportFormat parsed = ExportFormat.parse(format);
        if (parsed == null) {
            throw ApiException.invalidField("format", "format must be CSV or XLSX");
        }
        WidgetDataService.ExportFile file = widgetDataService.export(user.getId(), workspaceId, dashboardId, widgetId, parsed);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .contentType(MediaType.parseMediaType(file.format().contentType()))
                .contentLength(file.bytes().length)
                .cacheControl(CacheControl.noStore())
                .body(file.bytes());
    }
}
