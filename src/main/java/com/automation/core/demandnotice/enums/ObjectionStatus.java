package com.automation.core.demandnotice.enums;

public enum ObjectionStatus {
    PENDING,
    /** The objection succeeded: the notice cannot be enforced; revise or cancel it */
    UPHELD,
    /** The objection failed: enforcement may go ahead once the periods have passed */
    DISMISSED
}
