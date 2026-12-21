package com.automation.core.settings;

import com.automation.config.CustomAuthenticationProvider;
import com.automation.config.JwtAuthenticationFilter;
import com.automation.config.SettingsChangeDeniedHandler;
import com.automation.config.WebSecurityConfig;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.settings.controller.SettingsController;
import com.automation.core.settings.dto.response.BrandingResponse;
import com.automation.core.settings.dto.response.PaymentConnectionTestResponse;
import com.automation.core.settings.dto.response.PaymentSettingsResponse;
import com.automation.core.settings.enums.BrandingAssetKind;
import com.automation.core.settings.enums.SettingsSource;
import com.automation.core.settings.model.BrandingAsset;
import com.automation.core.settings.service.BrandingService;
import com.automation.core.settings.service.PaymentConnectionTestService;
import com.automation.core.settings.service.PaymentSettingsService;
import com.automation.util.SecurityUtils;
import com.automation.util.jwt.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** /api/settings behind the app's real security filter chain and method security. */
@SpringJUnitWebConfig(SettingsControllerSecurityTest.Config.class)
class SettingsControllerSecurityTest {

    @Configuration
    @EnableWebMvc
    @EnableMethodSecurity
    @Import({WebSecurityConfig.class, JwtAuthenticationFilter.class, SettingsController.class,
            SettingsChangeDeniedHandler.class, GlobalExceptionHandler.class})
    static class Config {
    }

    static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
    static final String PAYMENT_BODY = """
            {"baseUrl":"https://api.paystack.co","callbackUrl":"https://eprocess.space/payment/callback",
             "allowedCallbackOrigins":["https://eprocess.space"],"publicKey":"pk_live_abc","secretKey":"sk_live_abcdefgh1a2b"}""";

    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean JwtUtil jwtUtil;
    @MockitoBean CustomAuthenticationProvider authenticationProvider;
    @MockitoBean BrandingService brandingService;
    @MockitoBean PaymentSettingsService paymentSettingsService;
    @MockitoBean PaymentConnectionTestService connectionTestService;

    @Autowired WebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        BrandingResponse branding = new BrandingResponse(null, null, null, null, null);
        when(brandingService.get()).thenReturn(branding);
        when(brandingService.update(any())).thenReturn(branding);
        when(brandingService.upload(any(), any())).thenReturn(branding);
        when(brandingService.delete(any())).thenReturn(branding);
        PaymentSettingsResponse payment = new PaymentSettingsResponse("PAYSTACK", "https://api.paystack.co", null, List.of(),
                null, true, "sk_live_••••1a2b", "LIVE", SettingsSource.PORTAL, LocalDateTime.of(2026, 12, 18, 10, 0), "Ada Obi");
        when(paymentSettingsService.get()).thenReturn(payment);
        when(paymentSettingsService.update(any())).thenReturn(payment);
        when(connectionTestService.test(any())).thenReturn(new PaymentConnectionTestResponse(true, "Connected to Paystack in live mode.", "LIVE"));
    }

    @Test
    void brandingIsPublicAndNullWhenNothingIsSaved() throws Exception {
        mvc.perform(get("/api/settings/branding"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appName").isEmpty())
                .andExpect(jsonPath("$.data.tagline").isEmpty())
                .andExpect(jsonPath("$.data.logoUrl").isEmpty())
                .andExpect(jsonPath("$.data.faviconUrl").isEmpty())
                .andExpect(jsonPath("$.data.updatedAt").isEmpty());
    }

    @Test
    void logoIsPublicWithItsTypeAndLongCache() throws Exception {
        when(brandingService.image(BrandingAssetKind.LOGO)).thenReturn(Optional.of(
                new BrandingAsset(BrandingAssetKind.LOGO, "image/png", PNG, 7, LocalDateTime.now(), "Ada Obi")));

        mvc.perform(get("/api/settings/branding/logo?v=7"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PNG))
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "public, max-age=31536000, immutable"))
                .andExpect(header().doesNotExist("Pragma"));
    }

    @Test
    void missingImageIs404() throws Exception {
        when(brandingService.image(BrandingAssetKind.FAVICON)).thenReturn(Optional.empty());
        mvc.perform(get("/api/settings/branding/favicon"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void onlyGetIsPublic() throws Exception {
        mvc.perform(put("/api/settings/branding").contentType(MediaType.APPLICATION_JSON).content("{\"appName\":\"Abia\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/settings/branding/logo")).andExpect(status().isForbidden());
        mvc.perform(get("/api/settings/payment")).andExpect(status().isForbidden());
        verify(brandingService, never()).update(any());
        verify(brandingService, never()).delete(any());
        verify(paymentSettingsService, never()).get();
    }

    @Test
    void adminWithSysCfgIsRefusedEverySettingsChange() throws Exception {
        RequestPostProcessor admin = user("admin@x.ng").authorities(
                () -> "ROLE_ADMIN", () -> "SYS_CFG");
        for (MockHttpServletRequestBuilder request : superAdminRequests()) {
            mvc.perform(request.with(admin))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(SecurityUtils.SETTINGS_DENIED));
        }
        verify(brandingService, never()).update(any());
        verify(brandingService, never()).upload(any(), any());
        verify(brandingService, never()).delete(any());
        verifyNoInteractions(paymentSettingsService, connectionTestService);
    }

    @Test
    void superAdminIsRefusedEverySettingsChange() throws Exception {
        RequestPostProcessor superAdmin = user("super@x.ng").authorities(() -> "ROLE_SUPERADMIN");
        for (MockHttpServletRequestBuilder request : superAdminRequests()) {
            mvc.perform(request.with(superAdmin))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Only a global admin can manage system settings"));
        }
        verifyNoInteractions(paymentSettingsService, connectionTestService);
        // Branding stays public
        mvc.perform(get("/api/settings/branding").with(superAdmin)).andExpect(status().isOk());
    }

    @Test
    void globalAdminCanUseEverySettingsEndpoint() throws Exception {
        // A global admin also holds ROLE_SUPERADMIN (CustomUserDetailsService adds it)
        RequestPostProcessor globalAdmin = user("global@x.ng").authorities(() -> "ROLE_GLOBALADMIN", () -> "ROLE_SUPERADMIN");
        for (MockHttpServletRequestBuilder request : superAdminRequests()) {
            mvc.perform(request.with(globalAdmin)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/settings/payment").with(globalAdmin))
                .andExpect(jsonPath("$.data.secretKeyHint").value("sk_live_••••1a2b"))
                .andExpect(jsonPath("$.data.secretKey").doesNotExist());
        mvc.perform(post("/api/settings/payment/test").with(globalAdmin).contentType(MediaType.APPLICATION_JSON).content(PAYMENT_BODY))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.mode").value("LIVE"));
    }

    private static List<MockHttpServletRequestBuilder> superAdminRequests() {
        MockMultipartFile file = new MockMultipartFile("file", "logo.png", "image/png", PNG);
        return List.of(
                put("/api/settings/branding").contentType(MediaType.APPLICATION_JSON).content("{\"appName\":\"Abia Digital\"}"),
                multipart("/api/settings/branding/logo").file(file),
                multipart("/api/settings/branding/favicon").file(file),
                delete("/api/settings/branding/logo"),
                delete("/api/settings/branding/favicon"),
                get("/api/settings/payment"),
                put("/api/settings/payment").contentType(MediaType.APPLICATION_JSON).content(PAYMENT_BODY),
                post("/api/settings/payment/test").contentType(MediaType.APPLICATION_JSON).content(PAYMENT_BODY));
    }
}
