package com.automation.core.settings;

import com.automation.config.PaystackProperties;
import com.automation.config.SettingsProperties;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.payment.client.PaystackClient;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.payment.service.FeeService;
import com.automation.core.payment.service.PaymentService;
import com.automation.core.payment.service.PaymentSettlementService;
import com.automation.core.settings.dto.request.UpdatePaymentSettingsRequest;
import com.automation.core.settings.dto.response.PaymentConnectionTestResponse;
import com.automation.core.settings.dto.response.PaymentSettingsResponse;
import com.automation.core.settings.enums.SettingsSource;
import com.automation.core.settings.model.SystemSetting;
import com.automation.core.settings.repository.SystemSettingRepository;
import com.automation.core.settings.service.PaymentConnectionTestService;
import com.automation.core.settings.service.PaymentSettingsService;
import com.automation.core.settings.service.SettingsEditor;
import com.automation.core.settings.service.SettingsEncryptor;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Paystack settings saved in an in-memory database, and the payment code reading them. Paystack is mocked. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:paymentsettings;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PaymentSettingsServiceTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = SystemSettingRepository.class)
    static class Config {
    }

    static final String ENV_KEY = "sk_test_environmentkey9z8y";
    static final String NEW_KEY = "sk_live_portalsavedkey1a2b";
    static final String CALLBACK = "https://eprocess.space/payment/callback";
    static final String NEW_CALLBACK = "https://portal.abia.gov.ng/payment/done";

    @Autowired SystemSettingRepository repository;

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private PaystackProperties properties;
    private SettingsProperties settingsProperties;
    private SettingsEncryptor encryptor;
    private PaymentSettingsService service;
    private MockRestServiceServer paystack;
    private PaystackClient client;

    @BeforeEach
    void setUp() {
        properties = new PaystackProperties();
        properties.setSecretKey(ENV_KEY);
        properties.setCallbackUrl(CALLBACK);
        properties.setAllowedCallbackOrigins(List.of("http://localhost:5173"));
        settingsProperties = new SettingsProperties();
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        settingsProperties.setEncryptionKey(Base64.getEncoder().encodeToString(key));
        service = newService(settingsProperties);

        RestClient.Builder builder = RestClient.builder();
        paystack = MockRestServiceServer.bindTo(builder).build();
        client = new PaystackClient(service, builder.build());
        signIn("global@x.ng", "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN");
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // --- reading ---

    @Test
    void beforeAnySaveTheConfiguredValuesAreShown() throws Exception {
        PaymentSettingsResponse settings = service.get();

        assertEquals(SettingsSource.DEFAULT, settings.source());
        assertEquals("PAYSTACK", settings.provider());
        assertEquals("https://api.paystack.co", settings.baseUrl());
        assertEquals(CALLBACK, settings.callbackUrl());
        assertEquals(List.of("http://localhost:5173"), settings.allowedCallbackOrigins());
        assertTrue(settings.secretKeySet());
        assertEquals("sk_test_••••9z8y", settings.secretKeyHint());
        assertEquals("TEST", settings.mode());
        assertNull(settings.updatedAt());
        assertNull(settings.updatedBy());
        assertFalse(json.writeValueAsString(settings).contains(ENV_KEY));
    }

    @Test
    void savedKeyIsEncryptedAndNeverReturned() throws Exception {
        PaymentSettingsResponse saved = service.update(request(NEW_KEY, "pk_live_publickey"));

        assertEquals(SettingsSource.PORTAL, saved.source());
        assertEquals("sk_live_••••1a2b", saved.secretKeyHint());
        assertEquals("LIVE", saved.mode());
        assertEquals("pk_live_publickey", saved.publicKey());
        assertEquals("Ada Obi", saved.updatedBy());
        assertNotNull(saved.updatedAt());
        String body = json.writeValueAsString(service.get());
        assertFalse(body.contains(NEW_KEY), body);
        assertFalse(body.contains(stored("payment.secret_key")), body);

        String stored = stored("payment.secret_key");
        assertNotEquals(NEW_KEY, stored);
        assertFalse(stored.contains("portalsavedkey"));
        assertEquals(NEW_KEY, encryptor.decrypt(stored, "payment.secret_key"));
        assertEquals(SettingsSource.PORTAL, service.get().source());
    }

    @Test
    void leavingTheSecretKeyOutKeepsTheSavedOne() {
        service.update(request(NEW_KEY, null));
        String stored = stored("payment.secret_key");

        PaymentSettingsResponse saved = service.update(new UpdatePaymentSettingsRequest("https://api.paystack.co",
                NEW_CALLBACK, List.of(), "pk_live_other", null));

        assertEquals(stored, stored("payment.secret_key"));
        assertEquals(NEW_KEY, service.effective().secretKey());
        assertEquals("sk_live_••••1a2b", saved.secretKeyHint());
        assertEquals(NEW_CALLBACK, saved.callbackUrl());
    }

    @Test
    void leavingTheSecretKeyOutKeepsTheEnvironmentKeyAndNeedsNoEncryption() {
        settingsProperties.setEncryptionKey(null);
        service = newService(settingsProperties);

        PaymentSettingsResponse saved = service.update(request(null, null));

        assertEquals(SettingsSource.PORTAL, saved.source());
        assertEquals(ENV_KEY, service.effective().secretKey());
        assertTrue(repository.findById("payment.secret_key").isEmpty());
    }

    // --- validation ---

    @Test
    void keysMustHaveThePaystackFormat() {
        assertBadRequest("A Paystack secret key starts with sk_live_ or sk_test_", request("pk_live_abc", null));
        assertBadRequest("A Paystack secret key starts with sk_live_ or sk_test_", request("sk_prod_abc", null));
        assertBadRequest("A Paystack public key starts with pk_live_ or pk_test_", request(NEW_KEY, "sk_live_abc"));
    }

    @Test
    void keysMustBeFromTheSameMode() {
        String message = "Use a public key and secret key from the same mode (both live or both test).";
        assertBadRequest(message, request(NEW_KEY, "pk_test_abc"));
        // The environment's key is a test key
        assertBadRequest(message, request(null, "pk_live_abc"));
        service.update(request(NEW_KEY, null));
        // Without a key sent, the saved live key is checked
        assertBadRequest(message, request(null, "pk_test_abc"));
        assertEquals("pk_live_abc", service.update(request(null, "pk_live_abc")).publicKey());
    }

    @Test
    void withoutAnyKeyTheSecretKeyIsRequired() {
        properties.setSecretKey("");
        service = newService(settingsProperties);
        assertBadRequest("Enter the Paystack secret key", request(null, null));
        assertBadRequest("Enter the Paystack secret key", request("  ", null));
    }

    @Test
    void apiAddressMustBePaystack() {
        for (String url : List.of("https://evil.example", "http://api.paystack.co", "https://api.paystack.co.evil.example",
                "https://user@api.paystack.co", "https://api.paystack.co:8443", "ftp://api.paystack.co", "", "not a url")) {
            assertBadRequest("Use the Paystack API address, https://api.paystack.co",
                    new UpdatePaymentSettingsRequest(url, CALLBACK, List.of(), null, NEW_KEY));
        }
        assertEquals("https://api.paystack.co", service.update(
                new UpdatePaymentSettingsRequest("https://API.paystack.co/", CALLBACK, List.of(), null, NEW_KEY)).baseUrl()
                .toLowerCase());

        settingsProperties.getPayment().setAllowedApiHosts(List.of("api.paystack.co", "paystack-proxy.abia.gov.ng"));
        assertEquals("https://paystack-proxy.abia.gov.ng", service.update(
                new UpdatePaymentSettingsRequest("https://paystack-proxy.abia.gov.ng", CALLBACK, List.of(), null, null)).baseUrl());
    }

    @Test
    void callbackAndSitesMustBeAbsoluteAddresses() {
        String site = "Each allowed callback site must be scheme://host[:port], for example https://eprocess.space";
        assertBadRequest("Enter the callback page as a full address starting with https:// or http://",
                new UpdatePaymentSettingsRequest("https://api.paystack.co", "/payment/callback", List.of(), null, NEW_KEY));
        for (String origin : List.of("https://eprocess.space/", "https://eprocess.space/pay", "eprocess.space",
                "javascript:alert(1)", "https://a@eprocess.space", "https://eprocess.space?x=1")) {
            assertBadRequest(site, new UpdatePaymentSettingsRequest("https://api.paystack.co", CALLBACK, List.of(origin), null, NEW_KEY));
        }
        PaymentSettingsResponse saved = service.update(new UpdatePaymentSettingsRequest("https://api.paystack.co", CALLBACK,
                List.of("https://EProcess.space", "http://localhost:5173", "https://eprocess.space"), null, NEW_KEY));
        assertEquals(List.of("https://eprocess.space", "http://localhost:5173"), saved.allowedCallbackOrigins());
    }

    @Test
    void withoutAnEncryptionKeyAKeyCannotBeSaved() {
        settingsProperties.setEncryptionKey("");
        service = newService(settingsProperties);

        ApiException e = assertThrows(ApiException.class, () -> service.update(request(NEW_KEY, null)));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatus());
        assertEquals("Settings encryption is not configured on the server", e.getMessage());
        assertTrue(repository.findAll().isEmpty());

        // A key that is not 32 bytes counts as not configured
        settingsProperties.setEncryptionKey(Base64.getEncoder().encodeToString(new byte[16]));
        assertFalse(new SettingsEncryptor(settingsProperties).isConfigured());
    }

    @Test
    void onlyGlobalAdminsCanReadOrChangePaymentSettings() {
        for (String[] authorities : new String[][]{{"ROLE_ADMIN", "SYS_CFG"}, {"ROLE_SUPERADMIN"}}) {
            signIn("admin@x.ng", authorities);
            assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> service.get());
            assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> service.update(request(NEW_KEY, null)));
            assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> tester().test(request(NEW_KEY, null)));
        }
    }

    // --- payments use the saved settings ---

    @Test
    void paymentsUseTheSavedKeyAndCallbackPage() {
        service.update(new UpdatePaymentSettingsRequest("https://api.paystack.co", NEW_CALLBACK, List.of(), null, NEW_KEY));

        paystack.expect(requestTo("https://api.paystack.co/transaction/initialize"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + NEW_KEY))
                .andExpect(jsonPath("$.callback_url").value(NEW_CALLBACK))
                .andRespond(withSuccess("{\"status\":true,\"data\":{\"authorization_url\":\"https://checkout.paystack.com/x\"}}",
                        MediaType.APPLICATION_JSON));

        signIn("c1@x.ng");
        assertEquals("https://checkout.paystack.com/x", paymentService().initialize("TRK-1", null).authorizationUrl());
        paystack.verify();
    }

    @Test
    void portalPagesMustBeOnTheSavedSites() {
        service.update(new UpdatePaymentSettingsRequest("https://api.paystack.co", NEW_CALLBACK,
                List.of("https://staging.abia.gov.ng"), null, NEW_KEY));
        signIn("c1@x.ng");
        // localhost:5173 was only allowed by the configured defaults
        ApiException e = assertThrows(ApiException.class, () -> paymentService().initialize("TRK-1", "http://localhost:5173/payment/callback"));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
    }

    // --- key change ---

    @Test
    void webhookSignedWithThePreviousKeyIsAcceptedOnlyDuringTheWindow() {
        service.update(request(NEW_KEY, null));
        byte[] body = "{\"event\":\"charge.success\"}".getBytes(StandardCharsets.UTF_8);

        assertTrue(client.isValidSignature(body, sign(NEW_KEY, body)));
        assertTrue(client.isValidSignature(body, sign(ENV_KEY, body)));
        assertFalse(client.isValidSignature(body, sign("sk_test_someoneelse", body)));
        assertNotEquals(ENV_KEY, stored("payment.previous_secret_key"));

        // 49 hours later (paystack.reconcile.lookback-hours is 48)
        SystemSetting changedAt = repository.findById("payment.secret_key_changed_at").orElseThrow();
        changedAt.setSettingValue(LocalDateTime.now().minusHours(49).toString());
        repository.save(changedAt);
        service.clearCache();

        assertFalse(client.isValidSignature(body, sign(ENV_KEY, body)));
        assertTrue(client.isValidSignature(body, sign(NEW_KEY, body)));
        assertTrue(repository.findById("payment.previous_secret_key").isEmpty());
    }

    @Test
    void verifyTriesThePreviousKeyForAPaymentItDoesNotKnow() {
        service.update(request(NEW_KEY, null));

        paystack.expect(requestTo("https://api.paystack.co/transaction/verify/PAY-1"))
                .andExpect(header("Authorization", "Bearer " + NEW_KEY))
                .andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
                        .body("{\"status\":false,\"message\":\"Transaction reference not found\"}"));
        paystack.expect(requestTo("https://api.paystack.co/transaction/verify/PAY-1"))
                .andExpect(header("Authorization", "Bearer " + ENV_KEY))
                .andRespond(withSuccess("{\"status\":true,\"data\":{\"status\":\"success\",\"amount\":1500000,\"currency\":\"NGN\"}}",
                        MediaType.APPLICATION_JSON));

        assertEquals("success", client.verify("PAY-1").status());
        paystack.verify();
    }

    // --- connection test ---

    @Test
    void connectionTestReportsARejectedKey() {
        paystack.expect(requestTo("https://api.paystack.co/transaction?perPage=1"))
                .andExpect(header("Authorization", "Bearer " + NEW_KEY))
                .andRespond(withUnauthorizedRequest().body("{\"status\":false,\"message\":\"Invalid key\"}"));

        ApiException e = assertThrows(ApiException.class, () -> tester().test(request(NEW_KEY, null)));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("Paystack rejected this secret key", e.getMessage());
        assertTrue(repository.findAll().isEmpty(), "a test saves nothing");
    }

    @Test
    void connectionTestReportsTheModeOfAnAcceptedKey() {
        paystack.expect(requestTo("https://api.paystack.co/transaction?perPage=1"))
                .andExpect(header("Authorization", "Bearer " + NEW_KEY))
                .andRespond(withSuccess("{\"status\":true,\"data\":[]}", MediaType.APPLICATION_JSON));

        PaymentConnectionTestResponse result = tester().test(request(NEW_KEY, null));

        assertEquals(new PaymentConnectionTestResponse(true, "Connected to Paystack in live mode.", "LIVE"), result);
        assertTrue(repository.findAll().isEmpty(), "a test saves nothing");
    }

    @Test
    void connectionTestWithoutAKeyUsesTheOneInForce() {
        paystack.expect(requestTo("https://api.paystack.co/transaction?perPage=1"))
                .andExpect(header("Authorization", "Bearer " + ENV_KEY))
                .andRespond(withSuccess("{\"status\":true,\"data\":[]}", MediaType.APPLICATION_JSON));

        assertEquals("TEST", tester().test(request(null, null)).mode());
    }

    @Test
    void connectionTestReportsAnUnreachableServer() {
        paystack.expect(requestTo("https://api.paystack.co/transaction?perPage=1"))
                .andRespond(withException(new IOException("timed out")));

        ApiException e = assertThrows(ApiException.class, () -> tester().test(request(NEW_KEY, null)));
        assertEquals(HttpStatus.BAD_GATEWAY, e.getStatus());
        assertEquals("Could not reach Paystack at https://api.paystack.co", e.getMessage());
    }

    @Test
    void connectionTestChecksTheApiAddressFirst() {
        ApiException e = assertThrows(ApiException.class, () -> tester().test(
                new UpdatePaymentSettingsRequest("https://evil.example", CALLBACK, List.of(), null, NEW_KEY)));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        paystack.verify();
    }

    // --- helpers ---

    private PaymentSettingsService newService(SettingsProperties settings) {
        SettingsEditor editor = mock(SettingsEditor.class);
        when(editor.email()).thenReturn("super@x.ng");
        when(editor.displayName()).thenReturn("Ada Obi");
        encryptor = new SettingsEncryptor(settings);
        return new PaymentSettingsService(repository, properties, settings, encryptor, editor, json);
    }

    private PaymentConnectionTestService tester() {
        return new PaymentConnectionTestService(service, client, mock(SettingsEditor.class));
    }

    private PaymentService paymentService() {
        User applicant = new User();
        applicant.setId(1L);
        applicant.setEmail("c1@x.ng");
        UserRepository users = mock(UserRepository.class);
        when(users.findByEmail("c1@x.ng")).thenReturn(Optional.of(applicant));
        ApplicationTrackingRepository tracking = mock(ApplicationTrackingRepository.class);
        when(tracking.findByTrackingReference("TRK-1")).thenReturn(Optional.of(ApplicationTracking.builder()
                .trackingReference("TRK-1").user(applicant).serviceId(ServiceType.COMMERCE_BUSINESS.name())
                .paymentStatus(PaymentStatus.UNPAID).build()));
        FeeService fees = mock(FeeService.class);
        when(fees.findFee(ServiceType.COMMERCE_BUSINESS)).thenReturn(Optional.of(new BigDecimal("15000.00")));
        PaymentRepository payments = mock(PaymentRepository.class);
        when(payments.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
        return new PaymentService(client, mock(PaymentSettlementService.class), payments, tracking, users, fees, properties, service);
    }

    private static UpdatePaymentSettingsRequest request(String secretKey, String publicKey) {
        return new UpdatePaymentSettingsRequest("https://api.paystack.co", CALLBACK, List.of("https://eprocess.space"), publicKey, secretKey);
    }

    private void assertBadRequest(String message, UpdatePaymentSettingsRequest request) {
        ApiException e = assertThrows(ApiException.class, () -> service.update(request), request.toString());
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus(), request.toString());
        assertEquals(message, e.getMessage(), request.toString());
    }

    private String stored(String key) {
        return repository.findById(key).orElseThrow().getSettingValue();
    }

    private static String sign(String key, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void signIn(String email, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null, authorities));
    }
}
