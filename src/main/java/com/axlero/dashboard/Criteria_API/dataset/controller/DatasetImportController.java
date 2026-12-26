package com.axlero.dashboard.Criteria_API.dataset.controller;

import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import com.axlero.dashboard.Criteria_API.dataset.dto.ImportResult;
import com.axlero.dashboard.Criteria_API.dataset.service.CsvImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/datasets/{datasetKey}/records")
@RequiredArgsConstructor
public class DatasetImportController {

    private final CsvImportService csvImportService;

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResult> importCsv(@AuthenticationPrincipal CustomUserDetails user,
                                                  @PathVariable Long workspaceId,
                                                  @PathVariable String datasetKey,
                                                  @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(csvImportService.importCsv(user.getId(), workspaceId, datasetKey, file));
    }
}
