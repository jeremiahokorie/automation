package com.automation.core.demandnotice.dto.request;

import com.automation.core.demandnotice.enums.DemandNoticeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Creates or replaces a draft. payerAddress: the address the notice will be served at; when left out, the
 * business address (with businessId) or the payer's profile address is used.
 */
public record DemandNoticeRequest(
        @NotNull(message = "Choose the payer") Long payerId,
        Long businessId,
        @NotNull(message = "type must be STANDARD or CONSOLIDATED") DemandNoticeType type,
        @Size(max = 500, message = "payerAddress must be at most 500 characters") String payerAddress,
        @Size(max = 1000, message = "notes must be at most 1000 characters") String notes,
        @NotEmpty(message = "Add at least one liability")
        @Size(max = 50, message = "A notice can have at most 50 liabilities") List<@Valid @NotNull DemandNoticeLineRequest> lines) {
}
