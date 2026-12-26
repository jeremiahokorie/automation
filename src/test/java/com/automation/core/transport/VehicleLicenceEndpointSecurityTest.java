package com.automation.core.transport;

import com.automation.config.FinalApprovalDeniedHandler;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.inspection.service.review.DocumentFile;
import com.automation.core.transport.controller.VehicleLicenceController;
import com.automation.core.transport.dto.response.VehicleLicenceResponse;
import com.automation.core.transport.service.VehicleLicenceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Who may call which licence endpoint, behind method security. */
@SpringJUnitConfig(VehicleLicenceEndpointSecurityTest.Config.class)
class VehicleLicenceEndpointSecurityTest {

    static final String DATA = "{\"ownerName\":\"Chidi Okafor\",\"vehicleCategory\":\"BUS\",\"plateNumber\":\"ABC123XY\","
            + "\"description\":\"Licence for my bus on the Aba to Umuahia route\",\"declarationAccepted\":true}";
    static final String COMMENT = "{\"comment\":\"Insurance expired\"}";

    @Configuration
    @EnableMethodSecurity
    @Import({VehicleLicenceController.class, FinalApprovalDeniedHandler.class})
    static class Config {
    }

    @MockitoBean VehicleLicenceService service;
    @Autowired ApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(VehicleLicenceController.class))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        when(service.apply(any(), any())).thenReturn(VehicleLicenceResponse.builder().id(42L).plateNumber("ABC123XY").build());
        when(service.document(7L, "passportPhoto")).thenReturn(new DocumentFile("photo.png", "image/png", new byte[]{1, 2}));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aCitizenCanApplyWithTheFormAndFilesAsMultipartParts() throws Exception {
        MockMultipartFile data = new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE, DATA.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile photo = new MockMultipartFile("passportPhoto", "p.pdf", "application/pdf", "%PDF-1.4".getBytes());

        perform(multipart("/api/transport/vehicle-licence/apply").file(data).file(photo), "ROLE_USER", "TRN_R", "TRN_W")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(42))
                .andExpect(jsonPath("$.data.plateNumber").value("ABC123XY"));
        verify(service).apply(argThat(r -> "Chidi Okafor".equals(r.getOwnerName()) && r.getDeclarationAccepted()),
                argThat((Map<String, org.springframework.web.multipart.MultipartFile> files) -> files.containsKey("passportPhoto")));
    }

    @Test
    void withoutTheTransportPermissionsEverythingIsRefused() throws Exception {
        MockMultipartFile data = new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE, DATA.getBytes(StandardCharsets.UTF_8));
        for (MockHttpServletRequestBuilder call : List.of(
                multipart("/api/transport/vehicle-licence/apply").file(data),
                multipart("/api/transport/vehicle-licence/7/renew").file(data),
                get("/api/transport/vehicle-licence"),
                get("/api/transport/vehicle-licence/summary"),
                get("/api/transport/vehicle-licence/7"),
                get("/api/transport/vehicle-licence/7/documents/passportPhoto"),
                get("/api/transport/vehicle-licence/7/licence"))) {
            perform(call, "ROLE_USER", "ENV_R", "ENV_W").andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }

    @Test
    void aCitizenCannotReviewRejectOrApprove() throws Exception {
        for (String action : List.of("review", "reject", "approve")) {
            perform(put("/api/transport/vehicle-licence/7/" + action).contentType(MediaType.APPLICATION_JSON).content(COMMENT),
                    "ROLE_USER", "TRN_R", "TRN_W").andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }

    @Test
    void anOfficerReviewsAndRejectsButOnlyASuperAdminApproves() throws Exception {
        String[] officer = {"ROLE_STAFF", "INSP_R", "INSP_W", "INSP_A", "TRN_R", "TRN_W", "TRN_A"};
        perform(put("/api/transport/vehicle-licence/7/review").contentType(MediaType.APPLICATION_JSON).content(COMMENT), officer)
                .andExpect(status().isOk());
        perform(put("/api/transport/vehicle-licence/7/reject").contentType(MediaType.APPLICATION_JSON).content(COMMENT), officer)
                .andExpect(status().isOk());
        perform(put("/api/transport/vehicle-licence/7/approve").contentType(MediaType.APPLICATION_JSON).content(COMMENT), officer)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only a super admin can give final approval"));
        verify(service).review(7L, "Insurance expired");
        verify(service).reject(7L, "Insurance expired");
        verify(service, never()).approve(any(), any());

        perform(put("/api/transport/vehicle-licence/7/approve").contentType(MediaType.APPLICATION_JSON).content(COMMENT), "ROLE_SUPERADMIN")
                .andExpect(status().isOk());
        verify(service).approve(7L, "Insurance expired");
    }

    @Test
    void aDocumentOpensInline() throws Exception {
        perform(get("/api/transport/vehicle-licence/7/documents/passportPhoto"), "ROLE_USER", "TRN_R")
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "private, no-store"));
    }

    private ResultActions perform(MockHttpServletRequestBuilder call, String... authorities) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", authorities));
        return mvc.perform(call);
    }
}
