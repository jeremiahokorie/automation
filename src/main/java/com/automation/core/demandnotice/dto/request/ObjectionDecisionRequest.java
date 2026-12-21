package com.automation.core.demandnotice.dto.request;

import com.automation.core.demandnotice.enums.ObjectionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ObjectionDecisionRequest(
        @NotNull(message = "decision must be UPHELD or DISMISSED") ObjectionStatus decision,
        @NotBlank(message = "Give the reasons for the decision")
        @Size(max = 1000, message = "The reasons must be at most 1000 characters") String note) {
}
