package com.automation.core.approval.controller;

import com.automation.config.SettingsChangeDeniedHandler;
import com.automation.core.approval.dto.request.SaveApprovalChainRequest;
import com.automation.core.approval.dto.response.ApprovalChainResponse;
import com.automation.core.approval.dto.response.ApproverRoleResponse;
import com.automation.core.approval.service.ApprovalChainService;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** How many approval levels each service has before final approval (global admins only). */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/settings/approval-levels")
@PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
@HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)
public class ApprovalChainController {

    private final ApprovalChainService chains;

    @GetMapping
    @Operation(summary = "Every service with its approval levels (global admin)")
    public ResponseEntity<AppResponse<List<ApprovalChainResponse>>> list() {
        return ok(chains.list());
    }

    @GetMapping("/roles")
    @Operation(summary = "Roles that can be given a level (global admin)")
    public ResponseEntity<AppResponse<List<ApproverRoleResponse>>> roles() {
        return ok(chains.approverRoles());
    }

    @PutMapping("/{serviceType}")
    @Operation(summary = "Replace a service's approval levels (global admin)",
            description = "An empty list goes back to the single officer review.")
    public ResponseEntity<AppResponse<ApprovalChainResponse>> save(@PathVariable String serviceType,
                                                                   @RequestBody(required = false) SaveApprovalChainRequest request) {
        return ok(chains.save(serviceType, request));
    }

    private static <T> ResponseEntity<AppResponse<T>> ok(T body) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), body));
    }
}
