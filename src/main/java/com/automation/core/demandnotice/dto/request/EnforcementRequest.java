package com.automation.core.demandnotice.dto.request;

import com.automation.core.demandnotice.enums.EnforcementStage;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** stage: REMINDER or FINAL_NOTICE. ENFORCEMENT has its own endpoint for super admins. */
public record EnforcementRequest(
        @NotNull(message = "stage must be REMINDER or FINAL_NOTICE") EnforcementStage stage,
        @Size(max = 1000, message = "details must be at most 1000 characters") String details) {
}
