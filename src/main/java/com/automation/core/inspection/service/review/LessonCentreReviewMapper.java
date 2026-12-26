package com.automation.core.inspection.service.review;

import com.automation.core.education.model.LessonCentre;
import com.automation.core.education.repository.LessonCentreRegistrationRepository;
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
public class LessonCentreReviewMapper implements ApplicationReviewMapper<LessonCentre> {

    private final LessonCentreRegistrationRepository repository;

    @Override public Set<ServiceType> serviceTypes() { return Set.of(ServiceType.LESSON_CENTRE_REG); }
    @Override public String label() { return ServiceType.LESSON_CENTRE_REG.getLabel(); }
    @Override public Optional<LessonCentre> linked(Inspection inspection) { return Optional.ofNullable(inspection.getLessonCentreRegistration()); }
    @Override public Optional<LessonCentre> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(LessonCentre c) {
        return new ReviewApplicant(text(c.getOwnerName()), text(c.getEmail()), text(c.getPhone()));
    }

    @Override
    public List<ReviewSection> sections(LessonCentre c) {
        return List.of(
                section("Lesson centre information",
                        field("Centre name", c.getCentreName()),
                        field("Subject specialisation", c.getSubjectSpecialization()),
                        field("Address", c.getAddress())),
                section("Owner and contact",
                        field("Owner name", c.getOwnerName()),
                        field("Phone number", c.getPhone()),
                        field("Email", c.getEmail())),
                section("Location", localGovernment(c.getLocalGovernment()), ward(c.getWard())));
    }
}
