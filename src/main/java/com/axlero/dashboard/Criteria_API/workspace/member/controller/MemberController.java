package com.axlero.dashboard.Criteria_API.workspace.member.controller;

import com.axlero.dashboard.Criteria_API.workspace.member.dto.AddMemberRequest;
import com.axlero.dashboard.Criteria_API.workspace.member.dto.MemberResponse;
import com.axlero.dashboard.Criteria_API.workspace.member.dto.UpdateMemberRoleRequest;
import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import com.axlero.dashboard.Criteria_API.workspace.member.service.MemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @GetMapping
    public ResponseEntity<List<MemberResponse>> list(@AuthenticationPrincipal CustomUserDetails user,
                                                     @PathVariable Long workspaceId) {
        return ResponseEntity.ok(memberService.list(user.getId(), workspaceId));
    }

    @PostMapping
    public ResponseEntity<MemberResponse> add(@AuthenticationPrincipal CustomUserDetails user,
                                              @PathVariable Long workspaceId,
                                              @Valid @RequestBody AddMemberRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(memberService.add(user.getId(), workspaceId, request));
    }

    @PutMapping("/{userId}")
    public ResponseEntity<MemberResponse> updateRole(@AuthenticationPrincipal CustomUserDetails user,
                                                     @PathVariable Long workspaceId,
                                                     @PathVariable Long userId,
                                                     @Valid @RequestBody UpdateMemberRoleRequest request) {
        return ResponseEntity.ok(memberService.updateRole(user.getId(), workspaceId, userId, request));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal CustomUserDetails user,
                                       @PathVariable Long workspaceId,
                                       @PathVariable Long userId) {
        memberService.remove(user.getId(), workspaceId, userId);
        return ResponseEntity.noContent().build();
    }
}
