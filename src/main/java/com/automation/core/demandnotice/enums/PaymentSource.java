package com.automation.core.demandnotice.enums;

public enum PaymentSource {
    /** Paid through Paystack against this notice */
    ONLINE,
    /** Paid against the notice this one revised, and carried over when it was issued */
    CARRIED_FORWARD
}
