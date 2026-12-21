package com.automation.core.payment;

import com.automation.config.PaystackProperties;
import com.automation.core.global.exception.ApiException;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.client.PaystackClient;
import com.automation.core.payment.client.PaystackTransaction;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.payment.service.PaymentSettlementService;
import com.automation.core.settings.service.EffectivePaymentSettings;
import com.automation.core.settings.service.PaymentSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentSettlementServiceTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private ApplicationWorkflowService workflowService;
    @Mock
    private com.automation.core.demandnotice.service.DemandNoticeSettlement demandNoticeSettlement;
    @InjectMocks
    private PaymentSettlementService settlement;

    private Payment payment;

    @BeforeEach
    void setUp() {
        payment = Payment.builder().reference("PAY-1").trackingReference("TRK-1")
                .amount(new BigDecimal("15000.00")).currency("NGN").status(TransactionStatus.PENDING).build();
        lenient().when(paymentRepository.findForUpdate("PAY-1")).thenReturn(Optional.of(payment));
    }

    @Test
    void successUnlocksTheApplicationExactlyOnce() {
        when(workflowService.confirmPayment("TRK-1", "PAY-1")).thenReturn(true);

        settlement.settle("PAY-1", result("success", 1_500_000, "NGN"));
        settlement.settle("PAY-1", result("success", 1_500_000, "NGN"));

        assertEquals(TransactionStatus.SUCCESS, payment.getStatus());
        assertNotNull(payment.getPaidAt());
        verify(workflowService, times(1)).confirmPayment("TRK-1", "PAY-1");
    }

    @Test
    void wrongAmountOrCurrencyDoesNotUnlock() {
        settlement.settle("PAY-1", result("success", 15_000, "NGN"));
        assertEquals(TransactionStatus.FAILED, payment.getStatus());
        settlement.settle("PAY-1", result("success", 1_500_000, "GHS"));
        assertEquals(TransactionStatus.FAILED, payment.getStatus());
        verifyNoInteractions(workflowService);
    }

    @Test
    void abandonedCheckoutStaysPending() {
        settlement.settle("PAY-1", result("abandoned", 1_500_000, "NGN"));
        assertEquals(TransactionStatus.PENDING, payment.getStatus());
        verifyNoInteractions(workflowService);
    }

    @Test
    void webhookSignatureIsChecked() {
        PaystackProperties properties = new PaystackProperties();
        PaymentSettingsService settings = mock(PaymentSettingsService.class);
        when(settings.effective()).thenAnswer(i -> EffectivePaymentSettings.fromProperties(properties));
        PaystackClient client = new PaystackClient(settings);
        // A missing key must never make signatures forgeable
        assertThrows(ApiException.class, () -> client.isValidSignature("{}".getBytes(), "abc"));

        properties.setSecretKey("key");
        // HMAC-SHA512 test vector for key "key"
        byte[] body = "The quick brown fox jumps over the lazy dog".getBytes();
        String signature = "b42af09057bac1e2d41708e48a902e09b5ff7f12ab428a4fe86653c73dd248fb"
                + "82f948a549f7b791a5b41915ee4d1ec3935357e4e2317250d0372afa2ebeeb3a";
        assertTrue(client.isValidSignature(body, signature));
        assertFalse(client.isValidSignature("tampered".getBytes(), signature));
        assertFalse(client.isValidSignature(body, null));
    }

    @Test
    void aDemandNoticePaymentGoesToTheNoticeNotTheApplicationWorkflow() {
        payment.setServiceType(com.automation.core.tracking.enums.ServiceType.DEMAND_NOTICE);
        payment.setTrackingReference("DN-2026-000001");

        settlement.settle("PAY-1", result("success", 1_500_000, "NGN"));
        settlement.settle("PAY-1", result("success", 1_500_000, "NGN"));

        assertEquals(TransactionStatus.SUCCESS, payment.getStatus());
        verify(demandNoticeSettlement, times(1)).apply(payment);
        verifyNoInteractions(workflowService);
    }

    private static PaystackTransaction result(String status, long kobo, String currency) {
        return new PaystackTransaction(status, kobo, currency, "card", "msg");
    }
}
