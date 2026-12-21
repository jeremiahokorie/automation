package com.automation.core.demandnotice.dto.request;

import jakarta.validation.constraints.Size;

/** Approve or reject. A note is required to reject. */
public record DecisionRequest(@Size(max = 500, message = "The note must be at most 500 characters") String note) {
}
