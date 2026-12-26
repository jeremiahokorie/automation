package com.automation.core.inspection.service.review;

import com.automation.core.health.model.HealthFacility;
import com.automation.core.health.repository.HealthFacilityRegistrationRepository;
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

@Component
@RequiredArgsConstructor
public class HealthFacilityReviewMapper implements ApplicationReviewMapper<HealthFacility> {

    private final HealthFacilityRegistrationRepository repository;

    @Override public Set<ServiceType> serviceTypes() { return Set.of(ServiceType.HEALTH_FACILITY_REG); }
    @Override public String label() { return ServiceType.HEALTH_FACILITY_REG.getLabel(); }
    @Override public Optional<HealthFacility> linked(Inspection inspection) { return Optional.ofNullable(inspection.getHealthFacilityRegistration()); }
    @Override public Optional<HealthFacility> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(HealthFacility f) {
        return new ReviewApplicant(text(f.getOwnerName()), text(f.getEmail()), text(f.getPhone()));
    }

    @Override
    public List<ReviewSection> sections(HealthFacility f) {
        return List.of(
                section("Facility information",
                        field("Facility name", f.getFacilityName()),
                        field("Facility type", f.getFacilityType()),
                        field("Address", f.getAddress())),
                section("Owner and contact",
                        field("Owner name", f.getOwnerName()),
                        field("Phone number", f.getPhone()),
                        field("Email", f.getEmail())),
                section("Location", localGovernment(f.getLocalGovernment()), ward(f.getWard())));
    }
}
