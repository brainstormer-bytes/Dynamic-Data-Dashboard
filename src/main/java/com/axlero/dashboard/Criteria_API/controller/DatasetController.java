package com.axlero.dashboard.Criteria_API.controller;

import com.axlero.dashboard.Criteria_API.dto.DatasetCreateRequest;
import com.axlero.dashboard.Criteria_API.dto.DatasetResponse;
import com.axlero.dashboard.Criteria_API.service.DatasetService;
import com.axlero.dashboard.Criteria_API.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/datasets")
@RequiredArgsConstructor
public class DatasetController {

    private final DatasetService datasetService;

    @GetMapping
    public ResponseEntity<List<DatasetResponse>> list(@AuthenticationPrincipal CustomUserDetails user,
                                                      @PathVariable Long workspaceId) {
        return ResponseEntity.ok(datasetService.list(user.getId(), workspaceId));
    }

    @PostMapping
    public ResponseEntity<DatasetResponse> create(@AuthenticationPrincipal CustomUserDetails user,
                                                  @PathVariable Long workspaceId,
                                                  @Valid @RequestBody DatasetCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(datasetService.create(user.getId(), workspaceId, request));
    }
}
