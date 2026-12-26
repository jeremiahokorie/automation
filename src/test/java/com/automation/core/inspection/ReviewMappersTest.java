package com.automation.core.inspection;

import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.inspection.dto.response.ReviewField;
import com.automation.core.inspection.service.review.*;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.util.enums.PermitType;
import com.automation.util.enums.SourceOfWaste;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ReviewMappersTest {

    private final List<ApplicationReviewMapper<?>> mappers = List.of(
            new BusinessReviewMapper(mock(com.automation.core.commerce.repository.BusinessRepository.class)),
            new EnvironmentReviewMapper(mock(com.automation.core.basepa.repository.EnvironmentRepository.class)),
            new SchoolReviewMapper(mock(com.automation.core.education.repository.SchoolRegistrationRepository.class)),
            new LessonCentreReviewMapper(mock(com.automation.core.education.repository.LessonCentreRegistrationRepository.class)),
            new HealthFacilityReviewMapper(mock(com.automation.core.health.repository.HealthFacilityRegistrationRepository.class)),
            new ResearchReviewMapper(mock(com.automation.core.health.repository.ResearchEthicalApprovalRepository.class)),
            new CustomaryLandReviewMapper(mock(com.automation.core.lands.repository.CustomaryAllocationRepository.class),
                    mock(com.automation.core.lands.repository.LandDocumentRepository.class),
                    mock(com.automation.core.lands.service.service.LandApplicationService.class)),
            new StatutoryLandReviewMapper(mock(com.automation.core.lands.repository.StatutoryApplicationRepository.class),
                    new StoredFileReader("/opt/uploads")),
            new com.automation.core.inspection.service.review.VehicleLicenceReviewMapper(
                    mock(com.automation.core.transport.repository.CommercialVehicleLicenceRepository.class),
                    mock(com.automation.core.transport.service.serviceImpl.TransportDocumentService.class)));

    @Test
    void everyApplicationTypeHasExactlyOneMapper() {
        Map<ServiceType, Long> count = mappers.stream().flatMap(m -> m.serviceTypes().stream())
                .collect(Collectors.groupingBy(t -> t, Collectors.counting()));
        Set<ServiceType> applications = EnumSet.copyOf(ServiceType.applications());
        assertEquals(applications, count.keySet());
        count.values().forEach(n -> assertEquals(1L, n));
    }

    @Test
    void valuesAreReadableText() {
        EnvironmentApplication e = new EnvironmentApplication();
        e.setPermitType(PermitType.Solid_Waste_Disposal);
        e.setWasteSource(SourceOfWaste.HOUSEHOLD);
        e.setHasEnvironmentalAudit(false);
        e.setWasteQuantity(12.50);
        e.setApplicationDate(LocalDate.of(2026, 3, 4));
        e.setDisposalMethod("  ");
        Map<String, String> values = new EnvironmentReviewMapper(null).sections(e).stream()
                .flatMap(s -> s.fields().stream())
                .filter(f -> f.value() != null)
                .collect(Collectors.toMap(ReviewField::label, ReviewField::value));
        assertEquals("Solid waste disposal", values.get("Permit type"));
        assertEquals("Household", values.get("Source of waste"));
        assertEquals("No", values.get("Environmental audit carried out"));
        assertEquals("12.5", values.get("Waste quantity"));
        assertEquals("2026-03-04", values.get("Application date"));
        assertFalse(values.containsKey("Disposal method"), "a blank value is null");
    }
}
