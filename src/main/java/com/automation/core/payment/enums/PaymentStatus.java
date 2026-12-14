package com.automation.core.payment.enums;

/** Whether an application's fee has been paid. Null on records created before online payment existed. */
public enum PaymentStatus {
    UNPAID,
    PAID
}
