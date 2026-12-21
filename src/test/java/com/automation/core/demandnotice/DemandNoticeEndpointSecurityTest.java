package com.automation.core.demandnotice;

import com.automation.config.DemandNoticeDecisionDeniedHandler;
import com.automation.core.demandnotice.controller.DemandNoticeController;
import com.automation.core.demandnotice.controller.MyDemandNoticeController;
import com.automation.core.demandnotice.service.DemandNoticeAdjustmentService;
import com.automation.core.demandnotice.service.DemandNoticeEnforcementService;
import com.automation.core.demandnotice.service.DemandNoticePaymentService;
import com.automation.core.demandnotice.service.DemandNoticeService;
import com.automation.core.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Who may call what, through the real controllers behind method security and the app's exception handler. Staff
 * prepare and issue; only super admins and global admins approve and reject notices, waivers, concessions and
 * cancellations, decide objections and authorise enforcement. A refused call never reaches the service.
 */
@SpringJUnitConfig(DemandNoticeEndpointSecurityTest.Config.class)
class DemandNoticeEndpointSecurityTest {

    static final String DENIED = "Only a super admin or global admin can make this decision on a demand notice";
    static final String NOTE = "{\"note\":\"Checked against the register\"}";

    @Configuration
    @EnableMethodSecurity
    @Import({DemandNoticeController.class, MyDemandNoticeController.class, DemandNoticeDecisionDeniedHandler.class})
    static class Config {
    }

    @MockitoBean DemandNoticeService noticeService;
    @MockitoBean DemandNoticeAdjustmentService adjustmentService;
    @MockitoBean DemandNoticeEnforcementService enforcementService;
    @MockitoBean DemandNoticePaymentService paymentService;

    @Autowired ApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(DemandNoticeController.class), context.getBean(MyDemandNoticeController.class))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        when(noticeService.list(any(), any(), any(), any(), anyBoolean(), any(), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(), org.springframework.data.domain.PageRequest.of(0, 10), 0));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void staffCannotMakeAnyDecision() throws Exception {
        for (MockHttpServletRequestBuilder decision : decisions()) {
            perform(decision, "ROLE_STAFF", "DN_R", "DN_W")
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(DENIED));
            perform(decision, "ROLE_ADMIN", "SYS_CFG", "DN_W", "INSP_A")
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(DENIED));
        }
        verifyNoInteractions(adjustmentService, enforcementService);
        verify(noticeService, never()).approve(any(), any());
        verify(noticeService, never()).reject(any(), any());
    }

    @Test
    void superAdminsAndGlobalAdminsCanDecide() throws Exception {
        for (String[] authorities : new String[][]{{"ROLE_SUPERADMIN"}, {"ROLE_GLOBALADMIN", "ROLE_SUPERADMIN"}}) {
            for (MockHttpServletRequestBuilder decision : decisions()) {
                perform(decision, authorities).andExpect(status().isOk());
            }
        }
        verify(noticeService, times(2)).approve(eq(1L), any());
        verify(adjustmentService, times(2)).approve(eq(1L), eq(2L), any());
        verify(adjustmentService, times(2)).decideObjection(eq(1L), eq(3L), any(), any());
        verify(enforcementService, times(2)).authorise(eq(1L), any());
    }

    @Test
    void staffWithDnWCanPrepareIssueAndServe() throws Exception {
        perform(post("/api/demand-notices/1/submit"), "ROLE_STAFF", "DN_W").andExpect(status().isOk());
        perform(post("/api/demand-notices/1/issue"), "ROLE_STAFF", "DN_W").andExpect(status().isOk());
        perform(json(post("/api/demand-notices/1/adjustments"), "{\"type\":\"WAIVER\",\"amount\":100,\"reason\":\"Payer was in hospital\",\"legalBasis\":\"s.40\"}"),
                "ROLE_STAFF", "DN_W").andExpect(status().isOk());
        perform(json(post("/api/demand-notices/1/enforcement"), "{\"stage\":\"REMINDER\"}"), "ROLE_STAFF", "DN_W").andExpect(status().isOk());
        verify(noticeService).issue(1L);
    }

    @Test
    void readOnlyStaffAndCitizensCannotPrepare() throws Exception {
        perform(post("/api/demand-notices/1/issue"), "ROLE_STAFF", "DN_R").andExpect(status().isForbidden());
        perform(get("/api/demand-notices"), "ROLE_STAFF", "DN_R").andExpect(status().isOk());
        perform(get("/api/demand-notices"), "ROLE_USER").andExpect(status().isForbidden());
        perform(get("/api/demand-notices/payers").param("search", "chika"), "ROLE_STAFF", "DN_R").andExpect(status().isForbidden());
        verify(noticeService, never()).issue(any());
        verify(noticeService, never()).findPayers(any());
    }

    @Test
    void invalidRequestsAreRefusedBeforeTheService() throws Exception {
        perform(json(post("/api/demand-notices"), "{\"type\":\"STANDARD\",\"lines\":[]}"), "ROLE_STAFF", "DN_W")
                .andExpect(status().isBadRequest());
        perform(json(post("/api/demand-notices/1/reject"), "{}"), "ROLE_SUPERADMIN").andExpect(status().isOk());
        perform(get("/api/demand-notices").param("status", "LOST"), "ROLE_STAFF", "DN_R").andExpect(status().isBadRequest());
        verify(noticeService, never()).create(any());
    }

    @Test
    void anySignedInPayerUsesTheirOwnEndpoints() throws Exception {
        perform(get("/api/demand-notices/mine"), "ROLE_USER").andExpect(status().isOk());
        perform(json(post("/api/demand-notices/mine/DN-2026-000001/objections"),
                "{\"grounds\":\"The land was sold to another person in 2024\"}"), "ROLE_USER").andExpect(status().isCreated());
        perform(post("/api/demand-notices/mine/DN-2026-000001/payments"), "ROLE_USER").andExpect(status().isOk());
        verify(paymentService).initialize("DN-2026-000001", null, null);
    }

    private static MockHttpServletRequestBuilder[] decisions() {
        return new MockHttpServletRequestBuilder[]{
                json(post("/api/demand-notices/1/approve"), NOTE),
                json(post("/api/demand-notices/1/reject"), NOTE),
                json(post("/api/demand-notices/1/adjustments/2/approve"), NOTE),
                json(post("/api/demand-notices/1/adjustments/2/reject"), NOTE),
                json(post("/api/demand-notices/1/objections/3/decision"), "{\"decision\":\"DISMISSED\",\"note\":\"The register shows the payer\"}"),
                json(post("/api/demand-notices/1/enforcement/authorise"), "{\"details\":\"Referred to the legal unit\"}")};
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private org.springframework.test.web.servlet.ResultActions perform(MockHttpServletRequestBuilder request, String... authorities) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("someone@x.ng", null, authorities));
        return mvc.perform(request);
    }
}
