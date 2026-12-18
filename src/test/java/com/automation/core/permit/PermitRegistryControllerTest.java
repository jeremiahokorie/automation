package com.automation.core.permit;

import com.automation.config.FlagDismissDeniedHandler;
import com.automation.config.PermitStatusDeniedHandler;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.permit.controller.PermitRegistryController;
import com.automation.core.permit.dto.response.PermitRecord;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.core.tracking.enums.ServiceType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** /api/permits behind method security and the app's exception handler. */
@SpringJUnitConfig(PermitRegistryControllerTest.Config.class)
class PermitRegistryControllerTest {

    @Configuration
    @EnableMethodSecurity
    @Import({PermitRegistryController.class, PermitStatusDeniedHandler.class, FlagDismissDeniedHandler.class})
    static class Config {
    }

    static final String REASON = "{\"reason\":\"Premises closed at inspection\"}";
    static final PermitRecord RECORD = new PermitRecord("TRK-1", ServiceType.COMMERCE_BUSINESS, "Business Registration",
            "Green Farms Ltd", "owner@x.ng", LocalDateTime.of(2026, 1, 10, 9, 0), PermitStatus.ACTIVE, null, null, null,
            0, null, null);

    @MockitoBean PermitRegistryService registry;
    @Autowired PermitRegistryController controller;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
        when(registry.list(any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(RECORD), PageRequest.of(0, 10), 1));
        when(registry.get(any())).thenReturn(RECORD);
        when(registry.flag(any(), any())).thenReturn(RECORD);
        when(registry.dismissFlags(any(), any())).thenReturn(RECORD);
        when(registry.changeStatus(any(), any(), any())).thenReturn(RECORD);
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void officersListWithFilters() throws Exception {
        as(get("/api/permits?page=1&size=5&status=suspended&serviceType=SCHOOL_REG&flagged=true&search=green"), null, "ROLE_STAFF", "INSP_W")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data.content[0].trackingReference").value("TRK-1"))
                .andExpect(jsonPath("$.data.content[0].serviceName").value("Business Registration"))
                .andExpect(jsonPath("$.data.content[0].latestFlag").isEmpty())
                .andExpect(jsonPath("$.data.content[0].history").doesNotExist());
        verify(registry).list(PermitStatus.SUSPENDED, ServiceType.SCHOOL_REG, true, "green", PageRequest.of(1, 5));

        as(get("/api/permits"), null, "ROLE_SUPERADMIN").andExpect(status().isOk());
        verify(registry).list(null, null, null, null, PageRequest.of(0, 10));
    }

    @Test
    void badFiltersAre400() throws Exception {
        as(get("/api/permits?status=EXPIRED"), null, "INSP_A").andExpect(status().isBadRequest());
        as(get("/api/permits?serviceType=NOPE"), null, "INSP_A").andExpect(status().isBadRequest());
        as(get("/api/permits?page=-1"), null, "INSP_A").andExpect(status().isBadRequest());
    }

    @Test
    void citizensCannotUseTheRegistry() throws Exception {
        as(get("/api/permits"), null, "ROLE_USER", "BUS_REG_R").andExpect(status().isForbidden());
        as(get("/api/permits/TRK-1"), null, "ROLE_USER").andExpect(status().isForbidden());
        as(post("/api/permits/TRK-1/flags"), REASON, "ROLE_USER", "BUS_REG_W").andExpect(status().isForbidden());
        verifyNoInteractions(registry);
    }

    @Test
    void officersCanFlag() throws Exception {
        as(post("/api/permits/TRK-1/flags"), REASON, "ROLE_STAFF", "INSP_A")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.trackingReference").value("TRK-1"));
        verify(registry).flag("TRK-1", "Premises closed at inspection");
    }

    @Test
    void onlySuperAdminsChangeStatus() throws Exception {
        String body = "{\"status\":\"SUSPENDED\",\"reason\":\"Unsafe premises\"}";
        for (String[] officer : new String[][]{{"ROLE_STAFF", "INSP_W", "INSP_A"}, {"ROLE_ADMIN", "SYS_CFG", "INSP_R"}}) {
            as(put("/api/permits/TRK-1/status"), body, officer)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.message").value("Only a super admin can suspend, reinstate or revoke a permit"));
        }
        verify(registry, never()).changeStatus(any(), any(), any());

        as(put("/api/permits/TRK-1/status"), body, "ROLE_SUPERADMIN").andExpect(status().isOk());
        verify(registry).changeStatus("TRK-1", "SUSPENDED", "Unsafe premises");
    }

    @Test
    void onlySuperAdminsDismissFlags() throws Exception {
        as(post("/api/permits/TRK-1/flags/dismiss"), REASON, "ROLE_STAFF", "INSP_A")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only a super admin can dismiss flags"));
        verify(registry, never()).dismissFlags(any(), any());

        as(post("/api/permits/TRK-1/flags/dismiss"), REASON, "ROLE_SUPERADMIN").andExpect(status().isOk());
    }

    @Test
    void serviceRefusalsKeepTheirStatusAndMessage() throws Exception {
        when(registry.changeStatus(eq("TRK-1"), eq("ACTIVE"), any()))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "This permit has been revoked and cannot be changed"));
        as(put("/api/permits/TRK-1/status"), "{\"status\":\"ACTIVE\"}", "ROLE_SUPERADMIN")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("This permit has been revoked and cannot be changed"));

        when(registry.get("TRK-X")).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Permit not found"));
        as(get("/api/permits/TRK-X"), null, "INSP_W")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Permit not found"));
    }

    private ResultActions as(MockHttpServletRequestBuilder request, String body, String... authorities) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u@x.ng", "p", authorities));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }
}
