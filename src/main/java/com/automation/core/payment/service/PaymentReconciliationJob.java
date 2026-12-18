package com.automation.core.payment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Settles payments that Paystack completed but that neither the webhook nor the portal's callback page reported,
 * e.g. when the webhook URL is not set or the applicant closed the tab before returning.
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "paystack.reconcile", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PaymentReconciliationJob {

    private final PaymentService paymentService;

    @Scheduled(initialDelayString = "${paystack.reconcile.initial-delay:PT1M}", fixedDelayString = "${paystack.reconcile.interval:PT5M}")
    public void run() {
        try {
            int paid = paymentService.reconcilePending();
            if (paid > 0) {
                log.info("Background payment check confirmed {} payment(s)", paid);
            }
        } catch (RuntimeException e) {
            log.warn("Background payment check failed: {}", e.getMessage());
        }
    }
}
