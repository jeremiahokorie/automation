package com.automation.core.demandnotice.dto.request;

import com.automation.core.demandnotice.enums.AdjustmentType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** A waiver or concession needs amount and legalBasis; a cancellation needs neither. lineNo left out spreads it. */
public record AdjustmentRequest(
        @NotNull(message = "type must be WAIVER, CONCESSION or CANCELLATION") AdjustmentType type,
        @Positive(message = "amount must be more than 0")
        @Digits(integer = 15, fraction = 2, message = "Amounts can have at most 2 decimal places") BigDecimal amount,
        Integer lineNo,
        @NotBlank(message = "Give the reason")
        @Size(min = 10, max = 500, message = "The reason must be between 10 and 500 characters") String reason,
        @Size(max = 300, message = "legalBasis must be at most 300 characters") String legalBasis) {
}
