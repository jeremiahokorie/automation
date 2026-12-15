package com.automation.core.global.controller;

import com.automation.core.global.dto.response.DashboardResponse;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.global.service.UserService.DashboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The controller as the app runs it: behind method security, with the app's exception handler. */
@SpringJUnitConfig(DashboardControllerSecurityTest.Config.class)
class DashboardControllerSecurityTest {

    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean
        DashboardService dashboardService() {
            DashboardService service = mock(DashboardService.class);
            DashboardResponse response = new DashboardResponse();
            response.setPendingEnvironmental(3);
            when(service.getDashboardSummary()).thenReturn(response);
            return service;
        }

        @Bean
        DashboardController dashboardController(DashboardService dashboardService) {
            return new DashboardController(dashboardService);
        }
    }

    @Autowired
    private DashboardController controller;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER", "BUS_REG_R", "REPORT_GEN"})
    void aUserWithoutDashboardAccessGets403() throws Exception {
        mvc.perform(get("/dashboard/summary"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_STAFF", "DASH_ACCESS"})
    void dashboardAccessGets200() throws Exception {
        mvc.perform(get("/dashboard/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingEnvironmental").value(3))
                .andExpect(jsonPath("$.rejectedStatutory").value(0))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @WithMockUser(authorities = "ROLE_SUPERADMIN")
    void superAdminGets200() throws Exception {
        mvc.perform(get("/dashboard/summary")).andExpect(status().isOk());
    }
}
