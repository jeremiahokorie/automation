package com.automation.core.payment;

import com.automation.config.PaystackProperties;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.payment.client.PaystackClient;
import com.automation.core.payment.client.PaystackTransaction;
import com.automation.core.payment.dto.response.PaymentResponse;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.payment.service.FeeService;
import com.automation.core.payment.service.PaymentService;
import com.automation.core.payment.service.PaymentSettlementService;
import com.automation.core.settings.service.EffectivePaymentSettings;
import com.automation.core.settings.service.PaymentSettingsService;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final String DEFAULT_CALLBACK = "https://eprocess.space/payment/callback";

    @Mock private PaystackClient paystackClient;
    @Mock private PaymentSettlementService settlementService;
    @Mock private PaymentRepository paymentRepository;
    @Mock private ApplicationTrackingRepository trackingRepository;
    @Mock private UserRepository userRepository;
    @Mock private FeeService feeService;
    @Mock private PaymentSettingsService paymentSettings;

    private PaystackProperties properties;
    private PaymentService service;
    private User applicant;

    @BeforeEach
    void setUp() {
        properties = new PaystackProperties();
        properties.setCallbackUrl(DEFAULT_CALLBACK);
        properties.setAllowedCallbackOrigins(List.of("http://localhost:5173"));
        service = new PaymentService(paystackClient, settlementService, paymentRepository, trackingRepository,
                userRepository, feeService, properties, paymentSettings);
        lenient().when(paymentSettings.effective()).thenAnswer(i -> EffectivePaymentSettings.fromProperties(properties));

        applicant = new User();
        applicant.setId(1L);
        applicant.setEmail("c1@x.ng");
        signIn("c1@x.ng");
        lenient().when(userRepository.findByEmail("c1@x.ng")).thenReturn(Optional.of(applicant));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // --- callback page ---

    @Test
    void portalCanNameItsOwnCallbackPageOnAnAllowedSite() {
        stubUnpaidApplication();
        when(paystackClient.initialize(anyString(), anyLong(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn("https://checkout.paystack.com/abc");
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        service.initialize("TRK-1", "http://localhost:5173/payment/callback");

        verify(paystackClient).initialize(eq("c1@x.ng"), eq(1_500_000L), eq("NGN"), anyString(), eq("TRK-1"),
                eq("http://localhost:5173/payment/callback"));
    }

    @Test
    void withoutACallbackPageTheConfiguredOneIsUsed() {
        stubUnpaidApplication();
        when(paystackClient.initialize(anyString(), anyLong(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn("https://checkout.paystack.com/abc");
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        service.initialize("TRK-1", null);

        verify(paystackClient).initialize(anyString(), anyLong(), anyString(), anyString(), anyString(), eq(DEFAULT_CALLBACK));
    }

    @Test
    void callbackOnAnotherSiteIsRefused() {
        for (String url : List.of("https://evil.example/payment/callback", "javascript:alert(1)",
                "http://localhost:5173@evil.example/x", "ftp://localhost:5173/x", "http://localhost:9999/x")) {
            ApiException e = assertThrows(ApiException.class, () -> service.initialize("TRK-1", url), url);
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatus(), url);
        }
        verifyNoInteractions(paystackClient);
    }

    @Test
    void unfinishedCheckoutForAnotherCallbackPageIsNotReused() {
        stubUnpaidApplication();
        Payment old = pending("PAY-OLD", "TRK-1");
        old.setCallbackUrl(DEFAULT_CALLBACK);
        when(paymentRepository.findFirstByTrackingReferenceAndStatusOrderByIdDesc("TRK-1", TransactionStatus.PENDING))
                .thenReturn(Optional.of(old));
        when(paystackClient.verify("PAY-OLD")).thenReturn(tx("abandoned"));
        when(settlementService.settle(eq("PAY-OLD"), any())).thenReturn(old);
        when(paystackClient.initialize(anyString(), anyLong(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn("https://checkout.paystack.com/new");
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        PaymentResponse response = service.initialize("TRK-1", "http://localhost:5173/payment/callback");

        assertEquals("https://checkout.paystack.com/new", response.authorizationUrl());
    }

    // --- "I have paid" ---

    @Test
    void confirmMarksAPaidCheckoutAsPaid() {
        Payment p = pending("PAY-1", "TRK-1");
        when(paymentRepository.findFirstByTrackingReferenceOrderByIdDesc("TRK-1")).thenReturn(Optional.of(p));
        when(paymentRepository.findByTrackingReferenceAndStatusOrderByIdDesc("TRK-1", TransactionStatus.PENDING))
                .thenReturn(List.of(p));
        when(paystackClient.verify("PAY-1")).thenReturn(tx("success"));
        Payment settled = pending("PAY-1", "TRK-1");
        settled.setStatus(TransactionStatus.SUCCESS);
        when(settlementService.settle(eq("PAY-1"), any())).thenReturn(settled);

        assertEquals(TransactionStatus.SUCCESS, service.confirm("TRK-1").status());
    }

    @Test
    void confirmOnSomeoneElsesApplicationIsNotFound() {
        User other = new User();
        other.setId(2L);
        Payment p = pending("PAY-1", "TRK-1");
        p.setUser(other);
        when(paymentRepository.findFirstByTrackingReferenceOrderByIdDesc("TRK-1")).thenReturn(Optional.of(p));

        assertThrows(RuntimeException.class, () -> service.confirm("TRK-1"));
        verifyNoInteractions(paystackClient);
    }

    // --- background check ---

    @Test
    void backgroundCheckSettlesPaidCheckoutsAndCarriesOnAfterAnError() {
        when(paystackClient.isConfigured()).thenReturn(true);
        Payment a = pending("PAY-A", "TRK-A");
        Payment b = pending("PAY-B", "TRK-B");
        when(paymentRepository.findTop100ByStatusAndCreatedAtAfterOrderByIdAsc(eq(TransactionStatus.PENDING), any(LocalDateTime.class)))
                .thenReturn(List.of(a, b));
        when(paystackClient.verify("PAY-A")).thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "down"));
        when(paystackClient.verify("PAY-B")).thenReturn(tx("success"));
        Payment settled = pending("PAY-B", "TRK-B");
        settled.setStatus(TransactionStatus.SUCCESS);
        when(settlementService.settle(eq("PAY-B"), any())).thenReturn(settled);

        assertEquals(1, service.reconcilePending());
    }

    @Test
    void backgroundCheckDoesNothingWithoutAKey() {
        when(paystackClient.isConfigured()).thenReturn(false);
        assertEquals(0, service.reconcilePending());
        verifyNoInteractions(paymentRepository);
    }

    private void stubUnpaidApplication() {
        ApplicationTracking tracking = ApplicationTracking.builder().trackingReference("TRK-1").user(applicant)
                .serviceId(ServiceType.COMMERCE_BUSINESS.name()).paymentStatus(PaymentStatus.UNPAID).build();
        when(trackingRepository.findByTrackingReference("TRK-1")).thenReturn(Optional.of(tracking));
        when(feeService.findFee(ServiceType.COMMERCE_BUSINESS)).thenReturn(Optional.of(new BigDecimal("15000.00")));
    }

    private Payment pending(String reference, String trackingReference) {
        return Payment.builder().reference(reference).trackingReference(trackingReference).user(applicant)
                .serviceType(ServiceType.COMMERCE_BUSINESS).amount(new BigDecimal("15000.00")).currency("NGN")
                .status(TransactionStatus.PENDING).build();
    }

    private static PaystackTransaction tx(String status) {
        return new PaystackTransaction(status, 1_500_000, "NGN", "card", "Approved");
    }

    private static void signIn(String email) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, "x", "ROLE_USER"));
    }
}
