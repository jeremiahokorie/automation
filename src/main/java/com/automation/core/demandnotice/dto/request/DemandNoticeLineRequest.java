package com.automation.core.demandnotice.dto.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DemandNoticeLineRequest(
        @NotNull(message = "Choose the MDA") Long mdaId,
        @NotNull(message = "Choose the revenue item") Long revenueHeadId,
        @Size(max = 500, message = "description must be at most 500 characters") String description,
        @NotBlank(message = "Give the law and section that impose this liability")
        @Size(max = 300, message = "legalBasis must be at most 300 characters") String legalBasis,
        @NotNull(message = "periodFrom is required") LocalDate periodFrom,
        @NotNull(message = "periodTo is required") LocalDate periodTo,
        @NotNull(message = "principal is required") @Positive(message = "principal must be more than 0")
        @Digits(integer = 15, fraction = 2, message = "Amounts can have at most 2 decimal places") BigDecimal principal,
        @PositiveOrZero(message = "penalty cannot be negative")
        @Digits(integer = 15, fraction = 2, message = "Amounts can have at most 2 decimal places") BigDecimal penalty,
        @PositiveOrZero(message = "interest cannot be negative")
        @Digits(integer = 15, fraction = 2, message = "Amounts can have at most 2 decimal places") BigDecimal interest) {
}
