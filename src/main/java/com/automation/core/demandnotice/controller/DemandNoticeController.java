package com.automation.core.demandnotice.controller;

import com.automation.config.DemandNoticeDecisionDeniedHandler;
import com.automation.core.demandnotice.dto.request.*;
import com.automation.core.demandnotice.dto.response.*;
import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.enums.DemandNoticeType;
import com.automation.core.demandnotice.service.DemandNoticeAdjustmentService;
import com.automation.core.demandnotice.service.DemandNoticeEnforcementService;
import com.automation.core.demandnotice.service.DemandNoticeService;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.global.exception.ApiException;
import com.automation.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Locale;

/**
 * Staff side of demand notices. DN_R reads; DN_W prepares, submits, issues, serves, revises, requests waivers,
 * concessions and cancellations, records objections and sends reminders and final notices. Approving and rejecting
 * (notices, waivers, concessions, cancellations), deciding objections and authorising enforcement are for super
 * admins and global admins only.
 */
@RestController
@RequestMapping("/api/demand-notices")
@RequiredArgsConstructor
public class DemandNoticeController {

    private static final int MAX_PAGE_SIZE = 100;

    private final DemandNoticeService noticeService;
    private final DemandNoticeAdjustmentService adjustmentService;
    private final DemandNoticeEnforcementService enforcementService;

    // --- reading ---

    @GetMapping
    @PreAuthorize(SecurityUtils.CAN_READ_DEMAND_NOTICES)
    @Operation(summary = "Demand notices, newest first",
            description = "status, type (STANDARD or CONSOLIDATED), payerId, mdaId, overdue=true, "
                    + "search: notice number, payer name, email or ABSIN")
    public ResponseEntity<AppResponse<Page<DemandNoticeSummary>>> list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status, @RequestParam(required = false) String type,
            @RequestParam(required = false) Long payerId, @RequestParam(required = false) Long mdaId,
            @RequestParam(defaultValue = "false") boolean overdue, @RequestParam(required = false) String search) {
        return ok(noticeService.list(parse(DemandNoticeStatus.class, status, "status"), parse(DemandNoticeType.class, type, "type"),
                payerId, mdaId, overdue, search, pageOf(page, size)));
    }

    @GetMapping("/dashboard")
    @PreAuthorize(SecurityUtils.CAN_READ_DEMAND_NOTICES)
    @Operation(summary = "Counts by status, overdue, waiting decisions, and amounts billed, reduced, paid and outstanding per MDA")
    public ResponseEntity<AppResponse<DemandNoticeDashboard>> dashboard() {
        return ok(noticeService.dashboard());
    }

    @GetMapping("/payers")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Find a payer by name, email, ABSIN, phone or NIN (at least 3 characters, 20 results)")
    public ResponseEntity<AppResponse<List<PayerOption>>> payers(@RequestParam String search) {
        return ok(noticeService.findPayers(search));
    }

    @GetMapping("/revenue-items")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Revenue items that can be billed for an MDA (all without mdaId), by name")
    public ResponseEntity<AppResponse<List<RevenueItemOption>>> revenueItems(@RequestParam(required = false) Long mdaId) {
        return ok(noticeService.revenueItems(mdaId));
    }

    @GetMapping("/{id}")
    @PreAuthorize(SecurityUtils.CAN_READ_DEMAND_NOTICES)
    @Operation(summary = "One notice with its liabilities, waivers, objections, payments and the caller's next actions")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> get(@PathVariable Long id) {
        return ok(noticeService.get(id));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize(SecurityUtils.CAN_READ_DEMAND_NOTICES)
    @Operation(summary = "Audit trail, newest first")
    public ResponseEntity<AppResponse<List<DemandNoticeEventResponse>>> history(@PathVariable Long id) {
        return ok(noticeService.history(id));
    }

    @GetMapping("/{id}/document")
    @PreAuthorize(SecurityUtils.CAN_READ_DEMAND_NOTICES)
    @Operation(summary = "The notice PDF as issued; stamped CANCELLED or REPLACED when it no longer applies")
    public ResponseEntity<Resource> document(@PathVariable Long id) {
        return pdf(noticeService.document(id));
    }

    @GetMapping("/adjustments/pending")
    @PreAuthorize(SecurityUtils.CAN_READ_DEMAND_NOTICES)
    @Operation(summary = "Waivers, concessions and cancellations waiting for a decision, oldest first")
    public ResponseEntity<AppResponse<Page<AdjustmentResponse>>> pendingAdjustments(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return ok(adjustmentService.pendingAdjustments(pageOf(page, size)));
    }

    @GetMapping("/objections/pending")
    @PreAuthorize(SecurityUtils.CAN_READ_DEMAND_NOTICES)
    @Operation(summary = "Objections waiting for a decision, oldest first")
    public ResponseEntity<AppResponse<Page<ObjectionResponse>>> pendingObjections(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return ok(adjustmentService.pendingObjections(pageOf(page, size)));
    }

    // --- preparing, issuing, serving, revising (DN_W) ---

    @PostMapping
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Create a draft")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> create(@Valid @RequestBody DemandNoticeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(AppResponse.of(HttpStatus.CREATED.value(), noticeService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Replace a draft or rejected notice")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> update(@PathVariable Long id, @Valid @RequestBody DemandNoticeRequest request) {
        return ok(noticeService.update(id, request));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Submit a draft or rejected notice for approval")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> submit(@PathVariable Long id) {
        return ok(noticeService.submit(id));
    }

    @PostMapping("/{id}/issue")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Issue an approved notice: numbers it, fixes its PDF and notifies the payer")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> issue(@PathVariable Long id) {
        return ok(noticeService.issue(id));
    }

    @PostMapping("/{id}/service")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Record service on the payer; the payment and objection periods run from it")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> service(@PathVariable Long id, @Valid @RequestBody ServiceRequest request) {
        return ok(noticeService.recordService(id, request));
    }

    @PostMapping("/{id}/revisions")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Start a revision of an issued notice (a new draft that replaces it once issued)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> revise(@PathVariable Long id, @Valid @RequestBody RevisionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(AppResponse.of(HttpStatus.CREATED.value(), noticeService.revise(id, request)));
    }

    @PostMapping("/{id}/adjustments")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Request a waiver, concession or cancellation (decided by a super admin)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> requestAdjustment(@PathVariable Long id, @Valid @RequestBody AdjustmentRequest request) {
        return ok(adjustmentService.request(id, request));
    }

    @PostMapping("/{id}/adjustments/{adjustmentId}/withdraw")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    public ResponseEntity<AppResponse<DemandNoticeResponse>> withdrawAdjustment(@PathVariable Long id, @PathVariable Long adjustmentId) {
        return ok(adjustmentService.withdraw(id, adjustmentId));
    }

    @PostMapping("/{id}/objections")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Record a written objection received at the office (receivedOn defaults to today)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> recordObjection(@PathVariable Long id, @Valid @RequestBody ObjectionRequest request) {
        return ok(adjustmentService.recordObjection(id, request));
    }

    @PostMapping("/{id}/enforcement")
    @PreAuthorize(SecurityUtils.CAN_WRITE_DEMAND_NOTICES)
    @Operation(summary = "Send a REMINDER or the FINAL_NOTICE, once the payment and objection periods are over")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> enforcementStep(@PathVariable Long id, @Valid @RequestBody EnforcementRequest request) {
        return ok(enforcementService.step(id, request.stage(), request.details()));
    }

    // --- decisions: super admin or global admin only ---

    @PostMapping("/{id}/approve")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = DemandNoticeDecisionDeniedHandler.class)
    @Operation(summary = "Approve a notice waiting for approval (super admin; not one you prepared or submitted)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> approve(@PathVariable Long id, @Valid @RequestBody(required = false) DecisionRequest request) {
        return ok(noticeService.approve(id, request == null ? null : request.note()));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = DemandNoticeDecisionDeniedHandler.class)
    @Operation(summary = "Reject a notice waiting for approval, with a note of 10 to 500 characters (super admin)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> reject(@PathVariable Long id, @Valid @RequestBody DecisionRequest request) {
        return ok(noticeService.reject(id, request.note()));
    }

    @PostMapping("/{id}/adjustments/{adjustmentId}/approve")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = DemandNoticeDecisionDeniedHandler.class)
    @Operation(summary = "Approve a waiver, concession or cancellation (super admin; not one you requested)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> approveAdjustment(@PathVariable Long id, @PathVariable Long adjustmentId,
                                                                               @Valid @RequestBody(required = false) DecisionRequest request) {
        return ok(adjustmentService.approve(id, adjustmentId, request == null ? null : request.note()));
    }

    @PostMapping("/{id}/adjustments/{adjustmentId}/reject")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = DemandNoticeDecisionDeniedHandler.class)
    @Operation(summary = "Reject a waiver, concession or cancellation, with a note (super admin)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> rejectAdjustment(@PathVariable Long id, @PathVariable Long adjustmentId,
                                                                              @Valid @RequestBody DecisionRequest request) {
        return ok(adjustmentService.reject(id, adjustmentId, request.note()));
    }

    @PostMapping("/{id}/objections/{objectionId}/decision")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = DemandNoticeDecisionDeniedHandler.class)
    @Operation(summary = "Uphold or dismiss an objection, with reasons (super admin)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> decideObjection(@PathVariable Long id, @PathVariable Long objectionId,
                                                                             @Valid @RequestBody ObjectionDecisionRequest request) {
        return ok(adjustmentService.decideObjection(id, objectionId, request.decision(), request.note()));
    }

    @PostMapping("/{id}/enforcement/authorise")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = DemandNoticeDecisionDeniedHandler.class)
    @Operation(summary = "Authorise enforcement after the final notice period (super admin)")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> authorise(@PathVariable Long id, @Valid @RequestBody EscalationRequest request) {
        return ok(enforcementService.authorise(id, request.details()));
    }

    // --- helpers ---

    static <E extends Enum<E>> E parse(Class<E> type, String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown " + name + " " + value);
        }
    }

    static PageRequest pageOf(int page, int size) {
        if (page < 0 || size < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page must be 0 or more and size at least 1");
        }
        return PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE));
    }

    static ResponseEntity<Resource> pdf(DemandNoticeService.NoticeDocument document) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(document.fileName()).build().toString())
                .body(new ByteArrayResource(document.content()));
    }

    static <T> ResponseEntity<AppResponse<T>> ok(T data) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), data));
    }
}
