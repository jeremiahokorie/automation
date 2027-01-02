package com.automation.core.approval.controller;

import com.automation.core.approval.dto.request.LevelDecisionRequest;
import com.automation.core.approval.dto.response.ApprovalProgressResponse;
import com.automation.core.approval.service.ApplicationApprovalService;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.inspection.dto.response.InspectionResponse;
import com.automation.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Level approvals. Who may decide a level depends on the application, so the service checks the role. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/inspection")
@PreAuthorize(SecurityUtils.CAN_VIEW_ALL_APPLICATIONS)
public class ApplicationApprovalController {

    private final ApplicationApprovalService approvals;

    @GetMapping("/approvals/mine")
    @Operation(summary = "Applications waiting for the caller's level, longest waiting first")
    public ResponseEntity<AppResponse<Page<InspectionResponse>>> mine(@RequestParam(defaultValue = "0") int page,
                                                                      @RequestParam(defaultValue = "20") int size) {
        return ok(approvals.mine(page, size));
    }

    @GetMapping("/{id}/approvals")
    @Operation(summary = "An application's approval levels and who has decided each")
    public ResponseEntity<AppResponse<ApprovalProgressResponse>> progress(@PathVariable Long id) {
        return ok(approvals.progress(id));
    }

    @PostMapping("/{id}/approvals")
    @Operation(summary = "Approve or reject at the current level")
    public ResponseEntity<AppResponse<ApprovalProgressResponse>> decide(@PathVariable Long id,
                                                                        @RequestBody(required = false) LevelDecisionRequest request) {
        return ok(approvals.decide(id, request));
    }

    private static <T> ResponseEntity<AppResponse<T>> ok(T body) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), body));
    }
}
