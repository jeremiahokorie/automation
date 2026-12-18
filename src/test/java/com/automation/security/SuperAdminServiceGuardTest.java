package com.automation.security;

import com.automation.core.basepa.dto.request.ApprovalRequest;
import com.automation.core.lands.repository.CertificateOfOccupancyRepository;
import com.automation.core.lands.repository.GroundRentRepository;
import com.automation.core.lands.repository.StatutoryAllocationRepository;
import com.automation.core.lands.service.serviceImpl.CertificateOfOccupancyServiceImpl;
import com.automation.core.lands.service.serviceImpl.GroundRentServiceImpl;
import com.automation.core.lands.service.serviceImpl.StatutoryAllocationServiceImpl;
import com.automation.core.mda.repository.mdaRepository;
import com.automation.core.revenue.dto.request.MdaRevenueHeadMappingRequest;
import com.automation.core.revenue.dto.request.RevenueHeadRequest;
import com.automation.core.revenue.repository.RevenueHeadRepository;
import com.automation.core.revenue.service.serviceImpl.RevenueHeadServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

/** The services refuse too, so a new caller of these methods can't skip the controller rule. */
@ExtendWith(MockitoExtension.class)
class SuperAdminServiceGuardTest {

    @Mock CertificateOfOccupancyRepository cofoRepository;
    @Mock StatutoryAllocationRepository statutoryRepository;
    @Mock GroundRentRepository groundRentRepository;
    @Mock RevenueHeadRepository revenueHeadRepository;
    @Mock mdaRepository mdaRepository;

    @InjectMocks CertificateOfOccupancyServiceImpl cofoService;
    @InjectMocks StatutoryAllocationServiceImpl statutoryService;
    @InjectMocks GroundRentServiceImpl groundRentService;
    @InjectMocks RevenueHeadServiceImpl revenueHeadService;

    private final ApprovalRequest comment = ApprovalRequest.builder().comment("ok").build();

    @BeforeEach
    void signInAsOfficerWithEveryOldPermission() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u@x.ng", "p",
                "ROLE_STAFF", "ROLE_ADMIN", "COO_A", "STAT_ALLOC_A", "GR_A", "SYS_CFG", "INSP_A"));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void landApprovalsRefuseOfficers() {
        refused(() -> cofoService.approveCofO(1L, comment), "Only a super admin can give final approval");
        refused(() -> statutoryService.approveStatutory(1L, comment), "Only a super admin can give final approval");
        refused(() -> groundRentService.approveGroundRent(1L, comment), "Only a super admin can give final approval");
        verifyNoInteractions(cofoRepository, statutoryRepository, groundRentRepository);
    }

    @Test
    void feeChangesRefuseAdmins() {
        RevenueHeadRequest fee = RevenueHeadRequest.builder().name("x").revenueHeadCode("COMMERCE_BUSINESS")
                .amount(BigDecimal.TEN).build();
        refused(() -> revenueHeadService.createRevenueHead(fee), "Only a super admin can change fees");
        refused(() -> revenueHeadService.updateRevenueHead(1L, fee), "Only a super admin can change fees");
        refused(() -> revenueHeadService.mapMdaToRevenueHead(MdaRevenueHeadMappingRequest.builder().mdaId(1L).revenueHeadId(2L).build()),
                "Only a super admin can change fees");
        verifyNoInteractions(revenueHeadRepository, mdaRepository);
    }

    private static void refused(Executable call, String message) {
        assertEquals(message, assertThrows(AccessDeniedException.class, call).getMessage());
    }
}
