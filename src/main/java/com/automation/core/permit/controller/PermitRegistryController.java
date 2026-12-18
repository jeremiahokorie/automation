package com.automation.core.permit.controller;

import com.automation.config.FlagDismissDeniedHandler;
import com.automation.config.PermitStatusDeniedHandler;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.global.exception.ApiException;
import com.automation.core.permit.dto.request.PermitReasonRequest;
import com.automation.core.permit.dto.request.PermitStatusRequest;
import com.automation.core.permit.dto.response.PermitRecord;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;

/** Register of issued permits and licences. Officers view and flag; only a super admin changes a permit's status. */
@RestController
@RequestMapping("/api/permits")
@RequiredArgsConstructor
public class PermitRegistryController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PermitRegistryService registryService;

    @GetMapping
    @PreAuthorize(SecurityUtils.IS_OFFICER)
    @Operation(summary = "Issued permits, newest first",
            description = "status: ACTIVE, SUSPENDED or REVOKED. flagged=true: with open flags; false: without. "
                    + "search: holder name, applicant email or tracking reference.")
    public ResponseEntity<AppResponse<Page<PermitRecord>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String serviceType,
            @RequestParam(required = false) Boolean flagged,
            @RequestParam(required = false) String search) {
        if (page < 0 || size < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page must be 0 or more and size at least 1");
        }
        PermitStatus permitStatus = status == null || status.isBlank() ? null : PermitRegistryService.parseStatus(status);
        return ok(registryService.list(permitStatus, parseServiceType(serviceType), flagged, search,
                PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE))));
    }

    @GetMapping("/{trackingReference}")
    @PreAuthorize(SecurityUtils.IS_OFFICER)
    @Operation(summary = "One permit with its history, newest first")
    public ResponseEntity<AppResponse<PermitRecord>> get(@PathVariable String trackingReference) {
        return ok(registryService.get(trackingReference));
    }

    @PostMapping("/{trackingReference}/flags")
    @PreAuthorize(SecurityUtils.IS_OFFICER)
    @Operation(summary = "Flag a permit for a super admin to look at", description = "reason: 10 to 500 characters")
    public ResponseEntity<AppResponse<PermitRecord>> flag(@PathVariable String trackingReference,
                                                          @RequestBody(required = false) PermitReasonRequest request) {
        return ok(registryService.flag(trackingReference, request == null ? null : request.reason()));
    }

    @PostMapping("/{trackingReference}/flags/dismiss")
    @PreAuthorize("hasRole('SUPERADMIN')")
    @HandleAuthorizationDenied(handlerClass = FlagDismissDeniedHandler.class)
    @Operation(summary = "Dismiss every open flag on a permit (super admin only)")
    public ResponseEntity<AppResponse<PermitRecord>> dismiss(@PathVariable String trackingReference,
                                                             @RequestBody(required = false) PermitReasonRequest request) {
        return ok(registryService.dismissFlags(trackingReference, request == null ? null : request.reason()));
    }

    @PutMapping("/{trackingReference}/status")
    @PreAuthorize("hasRole('SUPERADMIN')")
    @HandleAuthorizationDenied(handlerClass = PermitStatusDeniedHandler.class)
    @Operation(summary = "Suspend, reinstate (ACTIVE) or revoke a permit (super admin only)",
            description = "ACTIVE -> SUSPENDED or REVOKED; SUSPENDED -> ACTIVE or REVOKED. Revocation is final. "
                    + "A reason is required to suspend or revoke. The holder is emailed.")
    public ResponseEntity<AppResponse<PermitRecord>> changeStatus(@PathVariable String trackingReference,
                                                                  @RequestBody PermitStatusRequest request) {
        return ok(registryService.changeStatus(trackingReference, request.status(), request.reason()));
    }

    private static ServiceType parseServiceType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ServiceType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown serviceType " + value);
        }
    }

    private static <T> ResponseEntity<AppResponse<T>> ok(T data) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), data));
    }
}
