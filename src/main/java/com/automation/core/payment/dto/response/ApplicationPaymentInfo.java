package com.automation.core.payment.dto.response;

import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.tracking.enums.ServiceType;

import java.math.BigDecimal;

/** Returned on submission so the portal can send the applicant to payment. Amount is null if no fee is configured yet. */
public record ApplicationPaymentInfo(
        String trackingReference,
        ServiceType serviceType,
        BigDecimal amount,
        String currency,
        PaymentStatus paymentStatus) {
}
