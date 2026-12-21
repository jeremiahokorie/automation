package com.automation.core.demandnotice.enums;

/** Changes that need a super admin's approval once a notice exists. */
public enum AdjustmentType {
    /** Relief from penalty and interest */
    WAIVER,
    /** Reduction of the amount owed, principal included */
    CONCESSION,
    /** Withdraws the whole notice; only while nothing has been paid */
    CANCELLATION
}
