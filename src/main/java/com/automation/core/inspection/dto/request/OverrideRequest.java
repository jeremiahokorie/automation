package com.automation.core.inspection.dto.request;

/** A global admin's one-step decision on a pending application. */
public record OverrideRequest(
        /** APPROVED or REJECTED. */
        String decision,
        /** 10 to 500 characters, kept with the application and its tracking history. */
        String reason) {
}
