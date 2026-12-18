package com.automation.security;

import com.automation.config.FeeChangeDeniedHandler;
import com.automation.config.FinalApprovalDeniedHandler;
import com.automation.core.basepa.controller.EnvironmentController;
import com.automation.core.basepa.service.EnvironmentService.EnvironmentService;
import com.automation.core.commerce.controller.BusinessRegistrationController;
import com.automation.core.commerce.service.service.BusinessRegistrationService;
import com.automation.core.commerce.service.service.BusinessTypeService;
import com.automation.core.education.controller.EducationController;
import com.automation.core.education.service.EducationService;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.health.controller.HealthController;
import com.automation.core.health.service.HealthService;
import com.automation.core.lands.controller.CertificateOfOccupancyController;
import com.automation.core.lands.controller.GroundRentController;
import com.automation.core.lands.controller.StatutoryAllocationController;
import com.automation.core.lands.service.service.CertificateOfOccupancyService;
import com.automation.core.lands.service.service.GroundRentService;
import com.automation.core.lands.service.service.StatutoryAllocationService;
import com.automation.core.revenue.controller.RevenueHeadController;
import com.automation.core.revenue.service.service.RevenueHeadService;
import com.automation.util.FileStorageUtil;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Final approvals and fee changes, through the real controllers behind method security and the app's exception
 * handler. Services are mocks: a refused call must never reach them.
 */
@SpringJUnitConfig(SuperAdminOnlyEndpointsTest.Config.class)
class SuperAdminOnlyEndpointsTest {

    static final String APPROVAL_DENIED = "Only a super admin can give final approval";
    static final String FEE_DENIED = "Only a super admin can change fees";
    static final String COMMENT = "{\"comment\":\"ok\"}";
    static final String FEE = "{\"name\":\"Business Registration\",\"revenueHeadCode\":\"COMMERCE_BUSINESS\",\"amount\":15000}";

    @Configuration
    @EnableMethodSecurity
    @Import({CertificateOfOccupancyController.class, StatutoryAllocationController.class, GroundRentController.class,
            RevenueHeadController.class, BusinessRegistrationController.class, EnvironmentController.class,
            HealthController.class, EducationController.class,
            FinalApprovalDeniedHandler.class, FeeChangeDeniedHandler.class})
    static class Config {
    }

    @MockitoBean CertificateOfOccupancyService cofoService;
    @MockitoBean StatutoryAllocationService statutoryService;
    @MockitoBean GroundRentService groundRentService;
    @MockitoBean RevenueHeadService revenueHeadService;
    @MockitoBean BusinessRegistrationService businessService;
    @MockitoBean BusinessTypeService businessTypeService;
    @MockitoBean EnvironmentService environmentService;
    @MockitoBean HealthService healthService;
    @MockitoBean EducationService educationService;
    @MockitoBean FileStorageUtil fileStorageUtil;

    @Autowired
    private ApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                        context.getBean(CertificateOfOccupancyController.class),
                        context.getBean(StatutoryAllocationController.class),
                        context.getBean(GroundRentController.class),
                        context.getBean(RevenueHeadController.class),
                        context.getBean(BusinessRegistrationController.class),
                        context.getBean(EnvironmentController.class),
                        context.getBean(HealthController.class),
                        context.getBean(EducationController.class))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // --- Land approvals: were COO_A / STAT_ALLOC_A / GR_A, now super admin only ---

    @Test
    void cofoApprovalIsSuperAdminOnly() throws Exception {
        refused(put("/api/lands/certificate-of-occupancy/1/approve"), COMMENT, APPROVAL_DENIED, "ROLE_STAFF", "COO_A");
        refused(put("/api/lands/certificate-of-occupancy/1/approve"), COMMENT, APPROVAL_DENIED, "ROLE_ADMIN", "SYS_CFG", "COO_A");
        verify(cofoService, never()).approveCofO(any(), any());

        allowed(put("/api/lands/certificate-of-occupancy/1/approve"), COMMENT, "ROLE_SUPERADMIN");
        verify(cofoService).approveCofO(eq(1L), any());
    }

    @Test
    void statutoryAllocationApprovalIsSuperAdminOnly() throws Exception {
        refused(put("/api/lands/statutory-allocation/1/approve"), COMMENT, APPROVAL_DENIED, "ROLE_STAFF", "STAT_ALLOC_A");
        verify(statutoryService, never()).approveStatutory(any(), any());

        allowed(put("/api/lands/statutory-allocation/1/approve"), COMMENT, "ROLE_SUPERADMIN");
        verify(statutoryService).approveStatutory(eq(1L), any());
    }

    @Test
    void groundRentApprovalIsSuperAdminOnly() throws Exception {
        refused(put("/api/lands/ground-rent/1/approve"), COMMENT, APPROVAL_DENIED, "ROLE_STAFF", "GR_A");
        verify(groundRentService, never()).approveGroundRent(any(), any());

        allowed(put("/api/lands/ground-rent/1/approve"), COMMENT, "ROLE_SUPERADMIN");
        verify(groundRentService).approveGroundRent(eq(1L), any());
    }

    @Test
    void officersCanStillReject() throws Exception {
        allowed(put("/api/lands/certificate-of-occupancy/1/reject"), COMMENT, "ROLE_STAFF", "COO_A");
        allowed(put("/api/lands/statutory-allocation/1/reject"), COMMENT, "ROLE_STAFF", "STAT_ALLOC_A");
        allowed(put("/api/lands/ground-rent/1/reject"), COMMENT, "ROLE_STAFF", "GR_A");
        allowed(put("/business/BN1234567/reject"), COMMENT, "ROLE_STAFF", "BUS_REG_A");
        allowed(put("/api/environment/1/reject"), COMMENT, "ROLE_STAFF", "ENV_A");

        verify(cofoService).rejectCofO(eq(1L), any());
        verify(statutoryService).rejectStatutory(eq(1L), any());
        verify(groundRentService).rejectGrounRent(eq(1L), any());
        verify(businessService).rejectRequest(eq("BN1234567"), any());
        verify(environmentService).rejectRequest(eq(1L), any());
    }

    // --- Fees: were CAN_CONFIGURE (SUPERADMIN or SYS_CFG), now super admin only ---

    @Test
    void creatingAFeeIsSuperAdminOnly() throws Exception {
        refused(post("/revenue/create"), FEE, FEE_DENIED, "ROLE_ADMIN", "SYS_CFG");
        verify(revenueHeadService, never()).createRevenueHead(any());

        allowed(post("/revenue/create"), FEE, "ROLE_SUPERADMIN");
        verify(revenueHeadService).createRevenueHead(any());
    }

    @Test
    void changingAFeeIsSuperAdminOnly() throws Exception {
        refused(put("/revenue/7"), FEE, FEE_DENIED, "ROLE_ADMIN", "SYS_CFG");
        verify(revenueHeadService, never()).updateRevenueHead(any(), any());

        allowed(put("/revenue/7"), FEE, "ROLE_SUPERADMIN");
        verify(revenueHeadService).updateRevenueHead(eq(7L), any());
    }

    @Test
    void mappingAFeeToAMinistryIsSuperAdminOnly() throws Exception {
        String mapping = "{\"mdaId\":1,\"revenueHeadId\":2}";
        refused(post("/revenue/map-mda"), mapping, FEE_DENIED, "ROLE_ADMIN", "SYS_CFG");
        verify(revenueHeadService, never()).mapMdaToRevenueHead(any());

        allowed(post("/revenue/map-mda"), mapping, "ROLE_SUPERADMIN");
        verify(revenueHeadService).mapMdaToRevenueHead(any());
    }

    // --- Already super admin only: still refused, now with the message ---

    @Test
    void businessApprovalRefusesOfficers() throws Exception {
        refused(put("/business/BN1234567/approve"), COMMENT, APPROVAL_DENIED, "ROLE_STAFF", "BUS_REG_A", "INSP_A");
        refused(put("/business/BN1234567/approve"), COMMENT, APPROVAL_DENIED, "ROLE_ADMIN", "SYS_CFG", "BUS_REG_A");
        verify(businessService, never()).approveRequest(any(), any());

        allowed(put("/business/BN1234567/approve"), COMMENT, "ROLE_SUPERADMIN");
        verify(businessService).approveRequest(eq("BN1234567"), any());
    }

    @Test
    void environmentApprovalRefusesOfficers() throws Exception {
        refused(put("/api/environment/1/approve"), COMMENT, APPROVAL_DENIED, "ROLE_STAFF", "ENV_A", "INSP_A");
        verify(environmentService, never()).approveRequest(any(), any());

        allowed(put("/api/environment/1/approve"), COMMENT, "ROLE_SUPERADMIN");
        verify(environmentService).approveRequest(eq(1L), any());
    }

    @Test
    void healthApprovalRefusesOfficers() throws Exception {
        refused(put("/api/health/approve/1"), null, APPROVAL_DENIED, "ROLE_STAFF", "INSP_A", "INSP_W");
        verify(healthService, never()).updateFacilityStatus(any(), any(), any(), any());

        allowed(put("/api/health/approve/1"), null, "ROLE_SUPERADMIN");
        verify(healthService).updateFacilityStatus(eq(1L), any(), any(), any());
    }

    @Test
    void educationApprovalRefusesOfficers() throws Exception {
        refused(put("/api/education/approve/1"), null, APPROVAL_DENIED, "ROLE_STAFF", "INSP_A", "INSP_W");
        verify(educationService, never()).updateSchoolStatus(any(), any(), any(), any());

        allowed(put("/api/education/approve/1"), null, "ROLE_SUPERADMIN");
        verify(educationService).updateSchoolStatus(eq(1L), any(), any(), any());
    }

    private void refused(MockHttpServletRequestBuilder request, String body, String message, String... authorities) throws Exception {
        perform(request, body, authorities)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value(message));
    }

    private void allowed(MockHttpServletRequestBuilder request, String body, String... authorities) throws Exception {
        perform(request, body, authorities).andExpect(status().isOk());
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String body, String... authorities) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u@x.ng", "p", authorities));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }
}
