package com.automation.core.inspection.service.review;

import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.inspection.dto.response.ReviewApplicant;
import com.automation.core.inspection.dto.response.ReviewSection;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.tracking.enums.ServiceType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.automation.core.inspection.service.review.ReviewFields.*;

/** Environmental permit and its renewal (the same record). */
@Component
@RequiredArgsConstructor
public class EnvironmentReviewMapper implements ApplicationReviewMapper<EnvironmentApplication> {

    private final EnvironmentRepository repository;

    @Override public Set<ServiceType> serviceTypes() { return Set.of(ServiceType.BASEPA_ENV, ServiceType.BASEPA_ENV_RENEWAL); }
    @Override public String label() { return ServiceType.BASEPA_ENV.getLabel(); }
    @Override public Optional<EnvironmentApplication> linked(Inspection inspection) { return Optional.ofNullable(inspection.getEnvironment()); }
    @Override public Optional<EnvironmentApplication> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(EnvironmentApplication e) {
        return new ReviewApplicant(text(e.getApplicantName()), text(e.getEmail()), text(e.getPhone()));
    }

    @Override
    public List<ReviewSection> sections(EnvironmentApplication e) {
        return List.of(
                section("Applicant",
                        field("Applicant name", e.getApplicantName()),
                        field("Contact person", e.getContactPerson()),
                        field("Phone number", e.getPhone()),
                        field("Email", e.getEmail()),
                        field("Address", e.getAddress())),
                section("Permit",
                        field("Permit type", e.getPermitType()),
                        field("Application date", e.getApplicationDate())),
                section("Facility",
                        field("Facility name", e.getFacilityName()),
                        field("Facility address", e.getFacilityAddress()),
                        field("Industry type", e.getIndustryType()),
                        field("Operational licence number", e.getOperationalLicenseNumber()),
                        field("Environmental audit carried out", e.getHasEnvironmentalAudit())),
                section("Waste",
                        field("Waste description", e.getWasteDescription()),
                        field("Source of waste", e.getWasteSource()),
                        field("Waste quantity", e.getWasteQuantity()),
                        field("Disposal frequency", e.getDisposalFrequency()),
                        field("Disposal method", e.getDisposalMethod()),
                        field("Disposal location", e.getDisposalLocation())));
    }
}
