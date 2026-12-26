package com.automation.core.settings;

import com.automation.config.CustomAuthenticationProvider;
import com.automation.config.JwtAuthenticationFilter;
import com.automation.config.SettingsChangeDeniedHandler;
import com.automation.config.WebSecurityConfig;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.settings.controller.SignatoryController;
import com.automation.core.settings.dto.response.SignatoryResponse;
import com.automation.core.settings.enums.SignatoryKey;
import com.automation.core.settings.service.SignatoryService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** /api/settings/signatories behind the app's real security filter chain and method security. */
@SpringJUnitWebConfig(SignatoryControllerSecurityTest.Config.class)
class SignatoryControllerSecurityTest {

    @Configuration
    @EnableWebMvc
    @EnableMethodSecurity
    @Import({WebSecurityConfig.class, JwtAuthenticationFilter.class, SignatoryController.class,
            SettingsChangeDeniedHandler.class, GlobalExceptionHandler.class})
    static class Config {
    }

    static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
    static final byte[] PDF = "%PDF-1.4 sample".getBytes();

    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean JwtUtil jwtUtil;
    @MockitoBean CustomAuthenticationProvider authenticationProvider;
    @MockitoBean SignatoryService signatoryService;

    @Autowired WebApplicationContext context;
    private MockMvc mvc;

    private final SignatoryResponse health = new SignatoryResponse(SignatoryKey.HEALTH, "Ministry of Health",
            "Honourable Commissioner for Health", "Dr. Ngozi Okafor", "/api/settings/signatories/HEALTH/signature?v=3",
            List.of("Health Facility Licence", "Research Ethical Approval"), LocalDateTime.of(2026, 12, 26, 9, 30), "global@x.ng");

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(signatoryService.list()).thenReturn(List.of(health));
        when(signatoryService.update(any(), any())).thenReturn(health);
        when(signatoryService.upload(any(), any())).thenReturn(health);
        when(signatoryService.deleteSignature(any())).thenReturn(health);
        when(signatoryService.image(any())).thenReturn(new SignatoryService.SignatureImage("image/png", PNG));
        when(signatoryService.sample(any())).thenReturn(PDF);
    }

    @Test
    void everyEndpointIsRefusedToSuperAdminsOfficersAndCitizens() throws Exception {
        List<RequestPostProcessor> refused = List.of(
                user("super@x.ng").authorities(() -> "ROLE_SUPERADMIN"),
                user("officer@x.ng").authorities(() -> "ROLE_OFFICER", () -> "INSP_R", () -> "TRN_A"),
                user("citizen@x.ng").authorities(() -> "ROLE_USER", () -> "TRN_R"));
        for (RequestPostProcessor who : refused) {
            for (MockHttpServletRequestBuilder request : requests()) {
                mvc.perform(request.with(who))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.message").value(SecurityUtils.SETTINGS_DENIED));
            }
        }
        verifyNoInteractions(signatoryService);
    }

    @Test
    void nothingIsReachableWithoutAToken() throws Exception {
        for (MockHttpServletRequestBuilder request : requests()) {
            mvc.perform(request).andExpect(status().isForbidden());
        }
        verifyNoInteractions(signatoryService);
    }

    @Test
    void aGlobalAdminCanUseEveryEndpoint() throws Exception {
        RequestPostProcessor globalAdmin = globalAdmin();
        for (MockHttpServletRequestBuilder request : requests()) {
            mvc.perform(request.with(globalAdmin)).andExpect(status().isOk());
        }

        mvc.perform(get("/api/settings/signatories").with(globalAdmin))
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data[0].key").value("HEALTH"))
                .andExpect(jsonPath("$.data[0].ministry").value("Ministry of Health"))
                .andExpect(jsonPath("$.data[0].title").value("Honourable Commissioner for Health"))
                .andExpect(jsonPath("$.data[0].name").value("Dr. Ngozi Okafor"))
                .andExpect(jsonPath("$.data[0].signatureUrl").value("/api/settings/signatories/HEALTH/signature?v=3"))
                .andExpect(jsonPath("$.data[0].documents[1]").value("Research Ethical Approval"))
                .andExpect(jsonPath("$.data[0].updatedAt").exists())
                .andExpect(jsonPath("$.data[0].updatedBy").value("global@x.ng"));
        verify(signatoryService).update(eq("HEALTH"), argThat(r -> "Commissioner".equals(r.title()) && "Ada".equals(r.name())));
    }

    @Test
    void theSignatureIsServedUncachedWithItsType() throws Exception {
        mvc.perform(get("/api/settings/signatories/HEALTH/signature?v=3").with(globalAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PNG))
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void theSampleIsAnInlinePdf() throws Exception {
        mvc.perform(get("/api/settings/signatories/HEALTH/sample").with(globalAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF))
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"sample-permit.pdf\""));
    }

    private static RequestPostProcessor globalAdmin() {
        // A global admin also holds ROLE_SUPERADMIN (CustomUserDetailsService adds it)
        return user("global@x.ng").authorities(() -> "ROLE_GLOBALADMIN", () -> "ROLE_SUPERADMIN");
    }

    private static List<MockHttpServletRequestBuilder> requests() {
        MockMultipartFile file = new MockMultipartFile("file", "signature.png", "image/png", PNG);
        return List.of(
                get("/api/settings/signatories"),
                put("/api/settings/signatories/HEALTH").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Commissioner\",\"name\":\"Ada\"}"),
                multipart("/api/settings/signatories/HEALTH/signature").file(file),
                delete("/api/settings/signatories/HEALTH/signature"),
                get("/api/settings/signatories/HEALTH/signature"),
                get("/api/settings/signatories/HEALTH/sample"));
    }
}
