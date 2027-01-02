package com.automation.core.approval.enums;

/** WAITING for an earlier level, ACTIVE now, then APPROVED or REJECTED; SKIPPED if decided without it. */
public enum StepStatus {
    WAITING, ACTIVE, APPROVED, REJECTED, SKIPPED
}
