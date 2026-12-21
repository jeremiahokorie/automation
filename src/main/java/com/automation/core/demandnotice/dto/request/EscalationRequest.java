package com.automation.core.demandnotice.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** What enforcement is authorised, for example "Referred to the legal unit for recovery proceedings". */
public record EscalationRequest(
        @NotBlank(message = "Describe the enforcement being authorised")
        @Size(max = 1000, message = "details must be at most 1000 characters") String details) {
}
