package com.automation.core.demandnotice.service;

import com.automation.core.demandnotice.enums.DemandNoticeAction;
import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.enums.PaymentSource;
import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.core.demandnotice.model.DemandNoticePayment;
import com.automation.core.demandnotice.repository.DemandNoticePaymentRepository;
import com.automation.core.demandnotice.repository.DemandNoticeRepository;
import com.automation.core.global.exception.ApiException;
import com.automation.core.payment.model.Payment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Applies a successful Paystack payment to its notice. Called by PaymentSettlementService inside its transaction,
 * which holds the payment row lock; safe to call again for the same payment.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemandNoticeSettlement {

    private final DemandNoticeRepository noticeRepository;
    private final DemandNoticePaymentRepository paymentRepository;
    private final DemandNoticeSupport support;

    @Transactional
    public void apply(Payment payment) {
        if (paymentRepository.existsByPaymentId(payment.getId())) {
            return;
        }
        DemandNotice notice = noticeRepository.findByNumberForUpdate(payment.getTrackingReference())
                .orElseThrow(() -> new IllegalStateException("No demand notice " + payment.getTrackingReference()));
        // Paid on a notice that has since been revised: the money goes to the revision that replaced it
        while (notice.getStatus() == DemandNoticeStatus.SUPERSEDED && notice.getSupersededBy() != null) {
            notice = support.lock(notice.getSupersededBy().getId());
        }
        BigDecimal excess = DemandNoticeSupport.LIVE.contains(notice.getStatus())
                ? DemandNoticeSupport.allocatePayment(notice, payment.getAmount())
                : payment.getAmount();
        BigDecimal applied = payment.getAmount().subtract(excess);
        paymentRepository.save(DemandNoticePayment.builder().notice(notice).payment(payment).source(PaymentSource.ONLINE)
                .reference(payment.getReference()).amount(applied).excess(excess)
                .receivedAt(payment.getPaidAt() == null ? LocalDateTime.now() : payment.getPaidAt()).build());
        DemandNoticeStatus from = notice.getStatus();
        support.refreshStatus(notice, payment.getUser());
        support.record(notice, DemandNoticeAction.PAYMENT_RECEIVED, from, payment.getReference() + ": " + applied
                + " applied" + (excess.signum() > 0 ? ", " + excess + " not owed and due for refund" : ""), payment.getUser());
        if (excess.signum() > 0) {
            log.warn("Payment {} on demand notice {} exceeds what was owed by {}; a refund is due",
                    payment.getReference(), notice.getNoticeNumber(), excess);
        }
    }

    /** What the signed-in payer can pay now on their notice. */
    @Transactional(readOnly = true)
    public BigDecimal payableBalance(String noticeNumber, Long payerId) {
        DemandNotice notice = noticeRepository.findByNoticeNumber(noticeNumber)
                .filter(n -> n.getPayer().getId().equals(payerId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, DemandNoticeSupport.NOT_FOUND));
        if (!DemandNoticeSupport.LIVE.contains(notice.getStatus()) || notice.balance().signum() <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, notice.getStatus() == DemandNoticeStatus.SUPERSEDED
                    ? "This notice has been replaced by " + notice.getSupersededBy().getNoticeNumber() + ". Pay that notice instead"
                    : "Nothing is owed on this notice");
        }
        return notice.balance();
    }
}
