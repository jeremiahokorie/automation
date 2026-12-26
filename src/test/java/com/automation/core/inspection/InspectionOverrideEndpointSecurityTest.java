package com.automation.core.inspection;

import com.automation.config.OverrideDeniedHandler;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.inspection.controller.InspectionController;
import com.automation.core.inspection.dto.response.InspectionResponse;
import com.automation.core.inspection.dto.response.PendingApprovalSummary;
import com.automation.core.inspection.service.InspectionService.InspectionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Only global admins see the applications pending approval or override one; a refused call never reaches the service. */
@SpringJUnitConfig(InspectionOverrideEndpointSecurityTest.Config.class)
class InspectionOverrideEndpointSecurityTest {

    static final String DENIED = "Only a global admin can see or override applications pending approval";
    static final String BODY = "{\"decision\":\"APPROVED\",\"reason\":\"Inspected in person, all in order\"}";

    @Configuration
    @EnableMethodSecurity
    @Import({InspectionController.class, OverrideDeniedHandler.class})
    static class Config {
    }

    @MockitoBean InspectionService service;
    @MockitoBean com.automation.core.inspection.service.ApplicationReviewService reviewService;
    @Autowired ApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(InspectionController.class))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        when(service.getPendingApproval(anyInt(), anyInt(), any())).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        when(service.getPendingApprovalSummary()).thenReturn(new PendingApprovalSummary(5, 3, 2));
        when(service.override(any(), any())).thenReturn(InspectionResponse.builder().id(7L).overridden(true)
                .overriddenBy("Grace Admin").overrideReason("Inspected in person, all in order").build());
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void superAdminsAndOfficersAreRefused() throws Exception {
        for (String[] authorities : new String[][]{{"ROLE_SUPERADMIN"}, {"ROLE_STAFF", "INSP_R", "INSP_W", "INSP_A"}, {"ROLE_USER"}}) {
            for (MockHttpServletRequestBuilder call : calls()) {
                perform(call, authorities).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(DENIED));
            }
        }
        verifyNoInteractions(service);
    }

    @Test
    void aGlobalAdminGetsTheListTheSummaryAndTheOverride() throws Exception {
        perform(get("/inspection/pending-approval").param("waitingOn", "OFFICER"), "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(200));
        verify(service).getPendingApproval(0, 20, "OFFICER");

        perform(get("/inspection/pending-approval/summary"), "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.waitingOnOfficer").value(3))
                .andExpect(jsonPath("$.data.waitingOnSuperAdmin").value(2));

        perform(post("/inspection/7/override").contentType(MediaType.APPLICATION_JSON).content(BODY),
                "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.overridden").value(true))
                .andExpect(jsonPath("$.data.overriddenBy").value("Grace Admin"))
                .andExpect(jsonPath("$.data.overrideReason").value("Inspected in person, all in order"));
    }

    private List<MockHttpServletRequestBuilder> calls() {
        return List.of(get("/inspection/pending-approval"), get("/inspection/pending-approval/summary"),
                post("/inspection/7/override").contentType(MediaType.APPLICATION_JSON).content(BODY));
    }

    private ResultActions perform(MockHttpServletRequestBuilder call, String... authorities) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", authorities));
        return mvc.perform(call);
    }
}
