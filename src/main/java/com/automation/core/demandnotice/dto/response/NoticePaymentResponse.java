package com.automation.core.demandnotice.dto.response;

import com.automation.core.demandnotice.enums.PaymentSource;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** excess: received beyond what was owed, so due for refund. */
public record NoticePaymentResponse(PaymentSource source, String reference, BigDecimal amount, BigDecimal excess,
                                    LocalDateTime receivedAt) {
}
