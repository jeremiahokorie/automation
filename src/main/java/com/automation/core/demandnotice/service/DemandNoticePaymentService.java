package com.automation.core.demandnotice.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.payment.client.PaystackClient;
import com.automation.core.payment.dto.response.PaymentResponse;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.payment.service.FeeService;
import com.automation.core.payment.service.PaymentService;
import com.automation.core.payment.service.PaymentSettlementService;
import com.automation.core.tracking.enums.ServiceType;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The payer pays a notice through Paystack, in full or in part. Like PaymentService it holds no database transaction
 * while waiting for Paystack; PaymentSettlementService applies the result, whether from the callback page, the
 * webhook or the reconciliation job.
 */
@Service
@RequiredArgsConstructor
public class DemandNoticePaymentService {

    private final PaystackClient paystackClient;
    private final PaymentRepository paymentRepository;
    private final PaymentSettlementService settlementService;
    private final PaymentService paymentService;
    private final DemandNoticeSettlement settlement;
    private final DemandNoticeSupport support;

    public PaymentResponse initialize(String noticeNumber, BigDecimal requestedAmount, String requestedCallbackUrl) {
        User payer = support.requireCurrentUser();
        String callbackUrl = paymentService.resolveCallbackUrl(requestedCallbackUrl);
        BigDecimal balance = settlement.payableBalance(noticeNumber, payer.getId());
        BigDecimal amount = requestedAmount == null ? balance : requestedAmount;
        if (amount.compareTo(balance) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You can pay at most " + balance + ", the amount outstanding");
        }

        // Reuse an unfinished checkout for the same amount so the payer cannot pay twice by accident
        Optional<Payment> unfinished = paymentRepository.findFirstByTrackingReferenceAndStatusOrderByIdDesc(noticeNumber, TransactionStatus.PENDING);
        if (unfinished.isPresent()) {
            Payment checked = settlementService.settle(unfinished.get().getReference(), paystackClient.verify(unfinished.get().getReference()));
            if (checked.getStatus() == TransactionStatus.SUCCESS) {
                return PaymentResponse.from(checked);
            }
            if (checked.getStatus() == TransactionStatus.PENDING && checked.getAmount().compareTo(amount) == 0
                    && callbackUrl.equals(Objects.requireNonNullElse(checked.getCallbackUrl(), callbackUrl))) {
                return PaymentResponse.from(checked);
            }
        }

        String reference = "DNP-" + UUID.randomUUID();
        String authorizationUrl = paystackClient.initialize(payer.getEmail(), PaymentService.toKobo(amount), FeeService.CURRENCY,
                reference, noticeNumber, callbackUrl);
        return PaymentResponse.from(paymentRepository.save(Payment.builder().reference(reference).trackingReference(noticeNumber)
                .serviceType(ServiceType.DEMAND_NOTICE).user(payer).amount(amount).currency(FeeService.CURRENCY)
                .status(TransactionStatus.PENDING).authorizationUrl(authorizationUrl).callbackUrl(callbackUrl).build()));
    }

    /** "I have paid": re-checks the notice's unfinished payments with Paystack. */
    public PaymentResponse confirm(String noticeNumber) {
        return paymentService.confirm(noticeNumber);
    }
}
