package com.automation.core.payment.service;

import com.automation.core.demandnotice.service.DemandNoticeSettlement;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.client.PaystackTransaction;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.tracking.enums.ServiceType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** Applies a verified Paystack result. Safe to call repeatedly for the same reference. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentSettlementService {

    private final PaymentRepository paymentRepository;
    private final ApplicationWorkflowService workflowService;
    private final DemandNoticeSettlement demandNoticeSettlement;

    @Transactional
    public Payment settle(String reference, PaystackTransaction transaction) {
        Payment payment = paymentRepository.findForUpdate(reference)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        if (payment.getStatus() == TransactionStatus.SUCCESS) {
            return payment;
        }

        payment.setChannel(transaction.channel());
        payment.setGatewayMessage(transaction.message());

        switch (transaction.status()) {
            case "success" -> {
                if (transaction.amount() != PaymentService.toKobo(payment.getAmount())
                        || !payment.getCurrency().equals(transaction.currency())) {
                    log.error("Payment {} expected {} {} but Paystack reports {} kobo {}", reference,
                            payment.getAmount(), payment.getCurrency(), transaction.amount(), transaction.currency());
                    payment.setStatus(TransactionStatus.FAILED);
                    payment.setGatewayMessage("The amount paid does not match the application fee. Please contact support.");
                } else {
                    payment.setStatus(TransactionStatus.SUCCESS);
                    payment.setPaidAt(LocalDateTime.now());
                    if (payment.getServiceType() == ServiceType.DEMAND_NOTICE) {
                        demandNoticeSettlement.apply(payment);
                    } else if (!workflowService.confirmPayment(payment.getTrackingReference(), reference)) {
                        log.warn("Payment {} is a duplicate for already paid application {}; a refund is due",
                                reference, payment.getTrackingReference());
                    }
                }
            }
            case "failed", "reversed" -> payment.setStatus(TransactionStatus.FAILED);
            default -> payment.setStatus(TransactionStatus.PENDING); // abandoned, ongoing, pending, processing, queued
        }
        return payment;
    }
}
