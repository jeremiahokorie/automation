package com.automation.core.demandnotice.controller;

import com.automation.core.demandnotice.dto.request.NoticePaymentRequest;
import com.automation.core.demandnotice.dto.request.ObjectionRequest;
import com.automation.core.demandnotice.dto.response.DemandNoticeResponse;
import com.automation.core.demandnotice.dto.response.DemandNoticeSummary;
import com.automation.core.demandnotice.dto.response.ObjectionResponse;
import com.automation.core.demandnotice.service.DemandNoticeAdjustmentService;
import com.automation.core.demandnotice.service.DemandNoticePaymentService;
import com.automation.core.demandnotice.service.DemandNoticeService;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.payment.dto.response.PaymentResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** The payer's side: their issued notices, the PDF, paying online and objecting. Only ever their own notices. */
@RestController
@RequestMapping("/api/demand-notices/mine")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class MyDemandNoticeController {

    private final DemandNoticeService noticeService;
    private final DemandNoticeAdjustmentService adjustmentService;
    private final DemandNoticePaymentService paymentService;

    @GetMapping
    @Operation(summary = "My demand notices, newest first")
    public ResponseEntity<AppResponse<Page<DemandNoticeSummary>>> list(@RequestParam(defaultValue = "0") int page,
                                                                       @RequestParam(defaultValue = "10") int size) {
        return DemandNoticeController.ok(noticeService.mine(DemandNoticeController.pageOf(page, size)));
    }

    @GetMapping("/{noticeNumber}")
    @Operation(summary = "One of my notices; actions lists PAY and OBJECT when allowed")
    public ResponseEntity<AppResponse<DemandNoticeResponse>> get(@PathVariable String noticeNumber) {
        return DemandNoticeController.ok(noticeService.mine(noticeNumber));
    }

    @GetMapping("/{noticeNumber}/document")
    @Operation(summary = "The notice PDF")
    public ResponseEntity<Resource> document(@PathVariable String noticeNumber) {
        return DemandNoticeController.pdf(noticeService.myDocument(noticeNumber));
    }

    @PostMapping("/{noticeNumber}/payments")
    @Operation(summary = "Start paying online, in full (no amount) or in part; returns the Paystack checkout URL")
    public ResponseEntity<AppResponse<PaymentResponse>> pay(@PathVariable String noticeNumber,
                                                            @Valid @RequestBody(required = false) NoticePaymentRequest request) {
        return DemandNoticeController.ok(paymentService.initialize(noticeNumber, request == null ? null : request.amount(),
                request == null ? null : request.callbackUrl()));
    }

    @PostMapping("/{noticeNumber}/payments/confirm")
    @Operation(summary = "\"I have paid\": checks unfinished payments with Paystack")
    public ResponseEntity<AppResponse<PaymentResponse>> confirm(@PathVariable String noticeNumber) {
        noticeService.mine(noticeNumber); // only my own notices
        return DemandNoticeController.ok(paymentService.confirm(noticeNumber));
    }

    @PostMapping("/{noticeNumber}/objections")
    @Operation(summary = "Object to my notice, within the objection period, stating the grounds (20 to 2000 characters)")
    public ResponseEntity<AppResponse<ObjectionResponse>> object(@PathVariable String noticeNumber,
                                                                 @Valid @RequestBody ObjectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(AppResponse.of(HttpStatus.CREATED.value(), adjustmentService.objectAsPayer(noticeNumber, request)));
    }
}
