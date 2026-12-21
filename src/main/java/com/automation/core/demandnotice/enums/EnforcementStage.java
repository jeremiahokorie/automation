package com.automation.core.demandnotice.enums;

/** Escalation after the payment and objection periods have passed. Each step needs the one before it. */
public enum EnforcementStage {
    REMINDER,
    FINAL_NOTICE,
    /** Authorised by a super admin, for legal enforcement */
    ENFORCEMENT
}
