package com.automation.core.demandnotice.dto.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** amount left out pays the whole balance. callbackUrl: portal page to return to, as for application payments. */
public record NoticePaymentRequest(
        @Positive(message = "amount must be more than 0")
        @Digits(integer = 15, fraction = 2, message = "Amounts can have at most 2 decimal places") BigDecimal amount,
        String callbackUrl) {
}
