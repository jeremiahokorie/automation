package com.automation.core.demandnotice;

import com.automation.core.demandnotice.service.DemandNoticePaymentService;
import com.automation.core.demandnotice.service.DemandNoticeSettlement;
import com.automation.core.demandnotice.service.DemandNoticeSupport;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.payment.client.PaystackClient;
import com.automation.core.payment.client.PaystackTransaction;
import com.automation.core.payment.dto.response.PaymentResponse;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.payment.service.PaymentService;
import com.automation.core.payment.service.PaymentSettlementService;
import com.automation.core.tracking.enums.ServiceType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DemandNoticePaymentServiceTest {

    static final String NUMBER = "DN-2026-000001";
    static final String CALLBACK = "https://portal.example/payment/callback";

    @Mock PaystackClient paystackClient;
    @Mock PaymentRepository paymentRepository;
    @Mock PaymentSettlementService settlementService;
    @Mock PaymentService paymentService;
    @Mock DemandNoticeSettlement settlement;
    @Mock DemandNoticeSupport support;
    @InjectMocks DemandNoticePaymentService service;

    User payer;

    @BeforeEach
    void setUp() {
        payer = new User();
        payer.setId(7L);
        payer.setEmail("payer@x.ng");
        when(support.requireCurrentUser()).thenReturn(payer);
        when(paymentService.resolveCallbackUrl(null)).thenReturn(CALLBACK);
        when(settlement.payableBalance(NUMBER, 7L)).thenReturn(new BigDecimal("25000.50"));
        lenient().when(paymentRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void withoutAnAmountThePayerPaysTheWholeBalance() {
        when(paymentRepository.findFirstByTrackingReferenceAndStatusOrderByIdDesc(NUMBER, TransactionStatus.PENDING)).thenReturn(Optional.empty());
        when(paystackClient.initialize(eq("payer@x.ng"), eq(2_500_050L), eq("NGN"), startsWith("DNP-"), eq(NUMBER), eq(CALLBACK)))
                .thenReturn("https://checkout.paystack.com/abc");

        PaymentResponse response = service.initialize(NUMBER, null, null);

        assertEquals("https://checkout.paystack.com/abc", response.authorizationUrl());
        verify(paymentRepository).save(argThat(p -> p.getServiceType() == ServiceType.DEMAND_NOTICE
                && p.getTrackingReference().equals(NUMBER) && p.getAmount().compareTo(new BigDecimal("25000.50")) == 0
                && p.getUser() == payer));
    }

    @Test
    void aPartPaymentCannotExceedTheBalance() {
        ApiException e = assertThrows(ApiException.class, () -> service.initialize(NUMBER, new BigDecimal("30000"), null));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        verifyNoInteractions(paystackClient);
    }

    @Test
    void anUnfinishedCheckoutForTheSameAmountIsReused() {
        Payment pending = Payment.builder().reference("DNP-1").trackingReference(NUMBER).serviceType(ServiceType.DEMAND_NOTICE)
                .amount(new BigDecimal("10000")).currency("NGN").status(TransactionStatus.PENDING)
                .authorizationUrl("https://checkout.paystack.com/old").callbackUrl(CALLBACK).build();
        when(paymentRepository.findFirstByTrackingReferenceAndStatusOrderByIdDesc(NUMBER, TransactionStatus.PENDING)).thenReturn(Optional.of(pending));
        PaystackTransaction ongoing = new PaystackTransaction("ongoing", 1_000_000, "NGN", null, null);
        when(paystackClient.verify("DNP-1")).thenReturn(ongoing);
        when(settlementService.settle("DNP-1", ongoing)).thenReturn(pending);

        assertEquals("https://checkout.paystack.com/old", service.initialize(NUMBER, new BigDecimal("10000"), null).authorizationUrl());
        verify(paystackClient, never()).initialize(any(), anyLong(), any(), any(), any(), any());
    }
}
