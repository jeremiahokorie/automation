package com.automation.core.demandnotice.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Starts a revision of an issued notice. lines left out copies the current liabilities for editing. */
public record RevisionRequest(
        @NotBlank(message = "Give the reason for the revision")
        @Size(min = 10, max = 500, message = "The reason must be between 10 and 500 characters") String reason,
        @Size(max = 50, message = "A notice can have at most 50 liabilities") List<@Valid @NotNull DemandNoticeLineRequest> lines) {
}
