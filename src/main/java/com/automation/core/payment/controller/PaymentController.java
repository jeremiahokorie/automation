package com.automation.core.payment.controller;

import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.payment.client.PaystackClient;
import com.automation.core.payment.dto.request.InitializePaymentRequest;
import com.automation.core.payment.dto.response.FeeResponse;
import com.automation.core.payment.dto.response.PaymentResponse;
import com.automation.core.payment.service.FeeService;
import com.automation.core.payment.service.PaymentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/payment")
public class PaymentController {

    private final PaymentService paymentService;
    private final FeeService feeService;
    private final PaystackClient paystackClient;
    private final ObjectMapper objectMapper;

    @GetMapping("/fees")
    @Operation(summary = "Current fee for each application type")
    public ResponseEntity<AppResponse<List<FeeResponse>>> getFees() {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), feeService.getFees()));
    }

    @PostMapping("/applications/{trackingReference}/initialize")
    @Operation(summary = "Start or resume payment for an application",
            description = "Redirect the applicant to authorizationUrl. If status is SUCCESS, an earlier attempt was already paid. "
                    + "The optional body's callbackUrl is the portal page Paystack returns to; it must be on an allowed site.")
    public ResponseEntity<AppResponse<PaymentResponse>> initialize(
            @PathVariable String trackingReference,
            @RequestBody(required = false) InitializePaymentRequest request) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(),
                paymentService.initialize(trackingReference, request == null ? null : request.callbackUrl())));
    }

    @PostMapping("/applications/{trackingReference}/confirm")
    @Operation(summary = "Check with Paystack whether an application's payment has gone through",
            description = "For an \"I have paid\" button, or when the applicant did not return through the callback page. "
                    + "Returns the latest payment; status SUCCESS means the application is now marked paid.")
    public ResponseEntity<AppResponse<PaymentResponse>> confirm(@PathVariable String trackingReference) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), paymentService.confirm(trackingReference)));
    }

    @GetMapping("/verify/{reference}")
    @Operation(summary = "Confirm a payment with Paystack after the applicant is redirected back")
    public ResponseEntity<AppResponse<PaymentResponse>> verify(@PathVariable String reference) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), paymentService.verify(reference)));
    }

    @GetMapping("/my-payments")
    @Operation(summary = "The signed-in applicant's payments, newest first")
    public ResponseEntity<AppResponse<Page<PaymentResponse>>> getMyPayments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(),
                paymentService.getMyPayments(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")))));
    }

    /** Public, authenticated by signature. A non-2xx response makes Paystack retry. */
    @PostMapping("/webhook")
    @Operation(summary = "Paystack webhook (called by Paystack only)")
    public ResponseEntity<Void> webhook(
            @RequestHeader(value = "x-paystack-signature", required = false) String signature,
            @RequestBody byte[] body) throws IOException {
        if (!paystackClient.isValidSignature(body, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        JsonNode event = objectMapper.readTree(body);
        if ("charge.success".equals(event.path("event").asText())) {
            paymentService.handleSuccessfulCharge(event.path("data").path("reference").asText());
        }
        return ResponseEntity.ok().build();
    }
}
