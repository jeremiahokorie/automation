package com.automation.core.payment.dto.request;

/**
 * Optional body for starting a payment.
 *
 * @param callbackUrl portal page Paystack returns the applicant to, e.g. {@code http://localhost:5173/payment/callback}.
 *                    Must be on an allowed site ({@code paystack.allowed-callback-origins}); omit it to use
 *                    {@code paystack.callback-url}.
 */
public record InitializePaymentRequest(String callbackUrl) {
}
