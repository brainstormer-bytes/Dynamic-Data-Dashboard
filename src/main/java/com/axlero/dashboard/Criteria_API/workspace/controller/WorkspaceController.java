package com.axlero.dashboard.Criteria_API.workspace.controller;

import com.axlero.dashboard.Criteria_API.workspace.dto.CreateWorkspaceRequest;
import com.axlero.dashboard.Criteria_API.pagination.PageResponse;
import com.axlero.dashboard.Criteria_API.workspace.member.dto.TransferOwnershipRequest;
import com.axlero.dashboard.Criteria_API.workspace.dto.WorkspaceResponse;
import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import com.axlero.dashboard.Criteria_API.workspace.member.service.MemberService;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controllers only translate HTTP. Who may do what is decided in the services through WorkspaceAccessService; the
 * caller is always the authenticated user from the JWT, never an id sent by the client.
 */
@RestController
@RequestMapping("/api/v1/workspaces")
@RequiredArgsConstructor
public class WorkspaceController {

    private final WorkspaceService workspaceService;
    private final MemberService memberService;

    @GetMapping
    public ResponseEntity<PageResponse<WorkspaceResponse>> list(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "false") boolean deleted) {
        return ResponseEntity.ok(workspaceService.list(user.getId(), deleted, page, size));
    }

    @PostMapping
    public ResponseEntity<WorkspaceResponse> create(@AuthenticationPrincipal CustomUserDetails user,
                                                    @Valid @RequestBody CreateWorkspaceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workspaceService.create(user.getId(), request.name()));
    }

    @DeleteMapping("/{workspaceId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal CustomUserDetails user,
                                       @PathVariable Long workspaceId,
                                       @RequestParam String confirmName) {
        workspaceService.softDelete(user.getId(), workspaceId, confirmName);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{workspaceId}/restore")
    public ResponseEntity<Void> restore(@AuthenticationPrincipal CustomUserDetails user,
                                        @PathVariable Long workspaceId) {
        workspaceService.restore(user.getId(), workspaceId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{workspaceId}/confirm-delete")
    public ResponseEntity<Void> confirmDelete(@AuthenticationPrincipal CustomUserDetails user,
                                              @PathVariable Long workspaceId) {
        workspaceService.confirmDelete(user.getId(), workspaceId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{workspaceId}/transfer-ownership")
    public ResponseEntity<Void> transferOwnership(@AuthenticationPrincipal CustomUserDetails user,
                                                  @PathVariable Long workspaceId,
                                                  @Valid @RequestBody TransferOwnershipRequest request) {
        memberService.transferOwnership(user.getId(), workspaceId, request.newAdminUserId());
        return ResponseEntity.noContent().build();
    }
}
