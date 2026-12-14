package com.automation.core.payment.client;

/** The parts of Paystack's verify response we rely on. Amount is in kobo. */
public record PaystackTransaction(String status, long amount, String currency, String channel, String message) {
}
