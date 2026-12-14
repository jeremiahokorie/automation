package com.automation.core.payment.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.payment.client.PaystackClient;
import com.automation.core.payment.dto.response.PaymentResponse;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Starts and checks application payments. Not transactional on purpose: no database
 * transaction is held open while waiting for Paystack.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaystackClient paystackClient;
    private final PaymentSettlementService settlementService;
    private final PaymentRepository paymentRepository;
    private final ApplicationTrackingRepository trackingRepository;
    private final UserRepository userRepository;
    private final FeeService feeService;

    /** Returns a checkout URL, or a SUCCESS payment if an earlier attempt turns out to have gone through. */
    public PaymentResponse initialize(String trackingReference) {
        User user = currentUser();
        ApplicationTracking tracking = trackingRepository.findByTrackingReference(trackingReference)
                .filter(t -> t.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));

        if (tracking.getPaymentStatus() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "This application does not require online payment");
        }
        if (tracking.getPaymentStatus() == PaymentStatus.PAID) {
            throw new ApiException(HttpStatus.CONFLICT, "This application has already been paid for");
        }

        ServiceType type = ServiceType.valueOf(tracking.getServiceId());
        BigDecimal fee = feeService.findFee(type).filter(amount -> amount.signum() > 0)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "No fee has been set for " + type.getLabel() + ". Please contact support."));

        // Reuse an unfinished checkout so the applicant cannot end up paying twice
        Optional<Payment> unfinished = paymentRepository
                .findFirstByTrackingReferenceAndStatusOrderByIdDesc(trackingReference, TransactionStatus.PENDING);
        if (unfinished.isPresent()) {
            Payment checked = check(unfinished.get().getReference());
            if (checked.getStatus() == TransactionStatus.SUCCESS
                    || (checked.getStatus() == TransactionStatus.PENDING && checked.getAmount().compareTo(fee) == 0)) {
                return PaymentResponse.from(checked);
            }
        }

        String reference = "PAY-" + UUID.randomUUID();
        String authorizationUrl = paystackClient.initialize(
                user.getEmail(), toKobo(fee), FeeService.CURRENCY, reference, trackingReference);

        return PaymentResponse.from(paymentRepository.save(Payment.builder()
                .reference(reference)
                .trackingReference(trackingReference)
                .serviceType(type)
                .user(user)
                .amount(fee)
                .currency(FeeService.CURRENCY)
                .status(TransactionStatus.PENDING)
                .authorizationUrl(authorizationUrl)
                .build()));
    }

    /** Called by the portal when Paystack redirects the applicant back. */
    public PaymentResponse verify(String reference) {
        User user = currentUser();
        Payment payment = paymentRepository.findByReference(reference)
                .filter(p -> p.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        return PaymentResponse.from(payment.getStatus() == TransactionStatus.SUCCESS ? payment : check(reference));
    }

    /** Called for a signed webhook. The result is still confirmed with Paystack before it is applied. */
    public void handleSuccessfulCharge(String reference) {
        if (paymentRepository.findByReference(reference).isEmpty()) {
            log.warn("Ignoring Paystack webhook for unknown reference {}", reference);
            return;
        }
        check(reference);
    }

    public Page<PaymentResponse> getMyPayments(Pageable pageable) {
        return paymentRepository.findByUser(currentUser(), pageable).map(PaymentResponse::from);
    }

    private Payment check(String reference) {
        return settlementService.settle(reference, paystackClient.verify(reference));
    }

    static long toKobo(BigDecimal naira) {
        return naira.movePointRight(2).longValueExact();
    }

    private User currentUser() {
        return userRepository.findByEmail(SecurityUtils.getCurrentUserEmail())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
