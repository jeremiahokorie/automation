package com.automation.core.global.service;

import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.education.dto.response.EducationSummaryResponse;
import com.automation.core.education.repository.SchoolRegistrationRepository;
import com.automation.core.education.service.EducationService;
import com.automation.core.global.dto.response.DashboardResponse;
import com.automation.core.global.service.ServiceImpl.DashboardServiceImpl;
import com.automation.core.health.dto.response.HealthSummaryResponse;
import com.automation.core.health.repository.HealthFacilityRegistrationRepository;
import com.automation.core.health.service.HealthService;
import com.automation.core.lands.repository.CertificateOfOccupancyRepository;
import com.automation.core.lands.repository.GroundRentRepository;
import com.automation.core.lands.repository.StatutoryAllocationRepository;
import com.automation.core.mda.repository.mdaRepository;
import com.automation.util.enums.Status;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DashboardServiceImplTest {

    private final EnvironmentRepository environment = mock(EnvironmentRepository.class);
    private final BusinessRepository business = mock(BusinessRepository.class);
    private final GroundRentRepository groundRent = mock(GroundRentRepository.class);
    private final StatutoryAllocationRepository statutory = mock(StatutoryAllocationRepository.class);
    private final CertificateOfOccupancyRepository certificates = mock(CertificateOfOccupancyRepository.class);
    private final EducationService education = mock(EducationService.class);
    private final HealthService health = mock(HealthService.class);
    private final SchoolRegistrationRepository schools = mock(SchoolRegistrationRepository.class);
    private final HealthFacilityRegistrationRepository facilities = mock(HealthFacilityRegistrationRepository.class);

    private final DashboardServiceImpl service = new DashboardServiceImpl(environment, business,
            mock(mdaRepository.class), groundRent, statutory, certificates, education, health, schools, facilities);

    @Test
    void fillsEveryCountTheDashboardReads() {
        when(environment.countByStatus(Status.PENDING)).thenReturn(4L);
        when(environment.countByStatus(Status.APPROVED)).thenReturn(5L);
        when(environment.countByStatus(Status.REJECTED)).thenReturn(6L);
        when(statutory.countByStatus(Status.REJECTED)).thenReturn(7L);
        when(groundRent.countByStatus(Status.REJECTED)).thenReturn(8L);
        when(education.getEducationSummary()).thenReturn(new EducationSummaryResponse(20, 9, 10, 11));
        when(health.getHealthSummary()).thenReturn(new HealthSummaryResponse(30, 12, 13, 14));

        DashboardResponse response = service.getDashboardSummary();

        assertEquals(4, response.getPendingEnvironmental());
        assertEquals(5, response.getApprovedEnvironmental());
        assertEquals(6, response.getTotalRejectedEnvironmental());
        assertEquals(7, response.getRejectedStatutory());
        assertEquals(8, response.getRejectedGroundRent());

        assertEquals(10, response.getApprovedSchools());
        assertEquals(10, response.getTotalApprovedSchools());
        assertEquals(11, response.getRejectedSchools());
        assertEquals(11, response.getTotalRejectedSchools());
        assertEquals(14, response.getRejectedHealthFacilities());
        assertEquals(14, response.getTotalRejectedHealthFacilities());
    }
}
