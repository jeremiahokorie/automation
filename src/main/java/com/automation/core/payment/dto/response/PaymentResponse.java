package com.automation.core.payment.dto.response;

import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.tracking.enums.ServiceType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(
        String reference,
        String trackingReference,
        ServiceType serviceType,
        String serviceName,
        BigDecimal amount,
        String currency,
        TransactionStatus status,
        String authorizationUrl,
        String channel,
        String message,
        LocalDateTime paidAt,
        LocalDateTime createdAt) {

    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getReference(), p.getTrackingReference(), p.getServiceType(),
                p.getServiceType().getLabel(), p.getAmount(), p.getCurrency(), p.getStatus(),
                p.getStatus() == TransactionStatus.PENDING ? p.getAuthorizationUrl() : null,
                p.getChannel(), p.getGatewayMessage(), p.getPaidAt(), p.getCreatedAt());
    }
}
