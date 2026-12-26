package com.automation.core.inspection.dto.response;

/** How many applications are pending approval, and whose decision they are waiting on. */
public record PendingApprovalSummary(long total, long waitingOnOfficer, long waitingOnSuperAdmin) {
}
