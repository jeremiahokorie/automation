package com.automation.core.payment.dto.response;

import com.automation.core.tracking.enums.ServiceType;

import java.math.BigDecimal;

/** Amount is null when no revenue head exists for the service. */
public record FeeResponse(ServiceType serviceType, String name, BigDecimal amount, String currency) {
}
