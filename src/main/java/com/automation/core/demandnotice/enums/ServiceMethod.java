package com.automation.core.demandnotice.enums;

/** How a notice was delivered to the payer. */
public enum ServiceMethod {
    PERSONAL,
    /** Left with an adult at the payer's address or place of business */
    SUBSTITUTED,
    /** Affixed at the payer's premises */
    AFFIXED,
    REGISTERED_POST,
    COURIER,
    EMAIL
}
