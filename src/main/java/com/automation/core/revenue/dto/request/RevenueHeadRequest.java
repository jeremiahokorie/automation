package com.automation.core.revenue.dto.request;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RevenueHeadRequest {
    @NotBlank
    private String name;
    /** For an application fee, use the ServiceType name, e.g. COMMERCE_BUSINESS. */
    @NotBlank
    private String revenueHeadCode;
    /** In naira. */
    @NotNull
    @Positive
    @Digits(integer = 12, fraction = 2)
    private BigDecimal amount;
}
