package com.automation.core.payment.service;

import com.automation.config.PaystackProperties;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.payment.client.PaystackClient;
import com.automation.core.payment.dto.response.PaymentResponse;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.settings.service.EffectivePaymentSettings;
import com.automation.core.settings.service.PaymentSettingsService;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Starts and checks application payments. Not transactional on purpose: no database
 * transaction is held open while waiting for Paystack.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaystackClient paystackClient;
    private final PaymentSettlementService settlementService;
    private final PaymentRepository paymentRepository;
    private final ApplicationTrackingRepository trackingRepository;
    private final UserRepository userRepository;
    private final FeeService feeService;
    private final PaystackProperties properties;
    /** Callback page and allowed sites in force, as saved in the portal or configured */
    private final PaymentSettingsService paymentSettings;

    /** Returns a checkout URL, or a SUCCESS payment if an earlier attempt turns out to have gone through. */
    public PaymentResponse initialize(String trackingReference) {
        return initialize(trackingReference, null);
    }

    /**
     * @param requestedCallbackUrl the portal page to return to after paying; null uses the callback URL in force
     */
    public PaymentResponse initialize(String trackingReference, String requestedCallbackUrl) {
        String callbackUrl = resolveCallbackUrl(requestedCallbackUrl);
        User user = currentUser();
        ApplicationTracking tracking = trackingRepository.findByTrackingReference(trackingReference)
                .filter(t -> t.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));

        if (tracking.getPaymentStatus() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "This application does not require online payment");
        }
        if (tracking.getPaymentStatus() == PaymentStatus.PAID) {
            throw new ApiException(HttpStatus.CONFLICT, "This application has already been paid for");
        }

        ServiceType type = ServiceType.valueOf(tracking.getServiceId());
        BigDecimal fee = feeService.findFee(type).filter(amount -> amount.signum() > 0)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "No fee has been set for " + type.getLabel() + ". Please contact support."));

        // Reuse an unfinished checkout so the applicant cannot end up paying twice
        Optional<Payment> unfinished = paymentRepository
                .findFirstByTrackingReferenceAndStatusOrderByIdDesc(trackingReference, TransactionStatus.PENDING);
        if (unfinished.isPresent()) {
            Payment checked = check(unfinished.get().getReference());
            if (checked.getStatus() == TransactionStatus.SUCCESS) {
                return PaymentResponse.from(checked);
            }
            // A checkout started for another portal page would send the applicant back to the wrong place
            if (checked.getStatus() == TransactionStatus.PENDING && checked.getAmount().compareTo(fee) == 0
                    && callbackUrl.equals(Objects.requireNonNullElse(checked.getCallbackUrl(), paymentSettings.effective().callbackUrl()))) {
                return PaymentResponse.from(checked);
            }
        }

        String reference = "PAY-" + UUID.randomUUID();
        String authorizationUrl = paystackClient.initialize(
                user.getEmail(), toKobo(fee), FeeService.CURRENCY, reference, trackingReference, callbackUrl);

        return PaymentResponse.from(paymentRepository.save(Payment.builder()
                .reference(reference)
                .trackingReference(trackingReference)
                .serviceType(type)
                .user(user)
                .amount(fee)
                .currency(FeeService.CURRENCY)
                .status(TransactionStatus.PENDING)
                .authorizationUrl(authorizationUrl)
                .callbackUrl(callbackUrl)
                .build()));
    }

    /** Called by the portal when Paystack redirects the applicant back. */
    public PaymentResponse verify(String reference) {
        User user = currentUser();
        Payment payment = paymentRepository.findByReference(reference)
                .filter(p -> p.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        return PaymentResponse.from(payment.getStatus() == TransactionStatus.SUCCESS ? payment : check(reference));
    }

    /**
     * Re-checks the application's unfinished payments with Paystack and returns the latest one. For the portal's
     * "I have paid" button, and for when the applicant never came back through the callback page.
     */
    public PaymentResponse confirm(String trackingReference) {
        User user = currentUser();
        Payment latest = paymentRepository.findFirstByTrackingReferenceOrderByIdDesc(trackingReference)
                .filter(p -> p.getUser().getId().equals(user.getId()) || SecurityUtils.canViewAllApplications())
                .orElseThrow(() -> new ResourceNotFoundException("No payment has been started for this application"));

        Payment result = latest;
        for (Payment pending : paymentRepository.findByTrackingReferenceAndStatusOrderByIdDesc(trackingReference, TransactionStatus.PENDING)) {
            Payment checked = check(pending.getReference());
            if (checked.getStatus() == TransactionStatus.SUCCESS) {
                return PaymentResponse.from(checked);
            }
            if (checked.getReference().equals(latest.getReference())) {
                result = checked;
            }
        }
        return PaymentResponse.from(result);
    }

    /**
     * Settles unfinished payments that Paystack has completed. A safety net for a missed webhook (for example
     * a server Paystack cannot reach) and for applicants who closed the page before returning to the portal.
     *
     * @return how many payments were confirmed as paid
     */
    public int reconcilePending() {
        if (!paystackClient.isConfigured()) {
            return 0;
        }
        LocalDateTime since = LocalDateTime.now().minusHours(properties.getReconcile().getLookbackHours());
        int paid = 0;
        for (Payment pending : paymentRepository.findTop100ByStatusAndCreatedAtAfterOrderByIdAsc(TransactionStatus.PENDING, since)) {
            try {
                if (check(pending.getReference()).getStatus() == TransactionStatus.SUCCESS) {
                    paid++;
                    log.info("Payment {} for {} confirmed by background check", pending.getReference(), pending.getTrackingReference());
                }
            } catch (RuntimeException e) {
                log.warn("Could not check payment {} with Paystack: {}", pending.getReference(), e.getMessage());
            }
        }
        return paid;
    }

    /** Called for a signed webhook. The result is still confirmed with Paystack before it is applied. */
    public void handleSuccessfulCharge(String reference) {
        if (paymentRepository.findByReference(reference).isEmpty()) {
            log.warn("Ignoring Paystack webhook for unknown reference {}", reference);
            return;
        }
        check(reference);
    }

    public Page<PaymentResponse> getMyPayments(Pageable pageable) {
        return paymentRepository.findByUser(currentUser(), pageable).map(PaymentResponse::from);
    }

    private Payment check(String reference) {
        return settlementService.settle(reference, paystackClient.verify(reference));
    }

    /** Accepts only http(s) pages on an allowed site, so a checkout can't be used to send applicants elsewhere. */
    public String resolveCallbackUrl(String requested) {
        EffectivePaymentSettings settings = paymentSettings.effective();
        if (requested == null || requested.isBlank()) {
            String configured = settings.callbackUrl();
            if (configured == null || configured.isBlank()) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Online payment is not configured");
            }
            return configured;
        }
        String origin = originOf(requested.trim());
        boolean allowed = origin != null && (origin.equals(originOf(settings.callbackUrl()))
                || settings.allowedCallbackOrigins().stream().map(PaymentService::originOf).anyMatch(origin::equals));
        if (!allowed) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "callbackUrl must be a page on the portal");
        }
        return requested.trim();
    }

    /** scheme://host[:port] in lower case, or null if the value is not an absolute http(s) URL. */
    public static String originOf(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(url.trim());
            String scheme = uri.getScheme() == null ? null : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!("http".equals(scheme) || "https".equals(scheme)) || uri.getHost() == null || uri.getRawUserInfo() != null) {
                return null;
            }
            return scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT) + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
        } catch (URISyntaxException e) {
            return null;
        }
    }

    public static long toKobo(BigDecimal naira) {
        return naira.movePointRight(2).longValueExact();
    }

    private User currentUser() {
        return userRepository.findByEmail(SecurityUtils.getCurrentUserEmail())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
