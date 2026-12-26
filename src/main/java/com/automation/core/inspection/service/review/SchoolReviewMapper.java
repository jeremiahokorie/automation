package com.automation.core.inspection.service.review;

import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.education.repository.SchoolRegistrationRepository;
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
public class SchoolReviewMapper implements ApplicationReviewMapper<SchoolRegistration> {

    private final SchoolRegistrationRepository repository;

    @Override public Set<ServiceType> serviceTypes() { return Set.of(ServiceType.SCHOOL_REG); }
    @Override public String label() { return ServiceType.SCHOOL_REG.getLabel(); }
    @Override public Optional<SchoolRegistration> linked(Inspection inspection) { return Optional.ofNullable(inspection.getSchoolRegistration()); }
    @Override public Optional<SchoolRegistration> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(SchoolRegistration s) {
        return new ReviewApplicant(text(s.getOwnerName()), text(s.getEmail()), text(s.getPhone()));
    }

    @Override
    public List<ReviewSection> sections(SchoolRegistration s) {
        return List.of(
                section("School information",
                        field("School name", s.getSchoolName()),
                        field("School type", s.getSchoolType()),
                        field("Address", s.getAddress())),
                section("Owner and contact",
                        field("Owner name", s.getOwnerName()),
                        field("Phone number", s.getPhone()),
                        field("Email", s.getEmail())),
                section("Location", localGovernment(s.getLocalGovernment()), ward(s.getWard())));
    }
}
