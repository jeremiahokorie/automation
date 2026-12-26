package com.automation.core.inspection.service.review;

import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.repository.BusinessRepository;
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

/** Business registration and its renewal (the same record). */
@Component
@RequiredArgsConstructor
public class BusinessReviewMapper implements ApplicationReviewMapper<BusinessRegistration> {

    private final BusinessRepository repository;

    @Override public Set<ServiceType> serviceTypes() { return Set.of(ServiceType.COMMERCE_BUSINESS, ServiceType.COMMERCE_BUSINESS_RENEWAL); }
    @Override public String label() { return ServiceType.COMMERCE_BUSINESS.getLabel(); }
    @Override public Optional<BusinessRegistration> linked(Inspection inspection) { return Optional.ofNullable(inspection.getBusinessRegistration()); }
    @Override public Optional<BusinessRegistration> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(BusinessRegistration b) {
        return new ReviewApplicant(text(b.getOwnerName()), text(b.getEmail()), text(b.getPhone()));
    }

    @Override
    public List<ReviewSection> sections(BusinessRegistration b) {
        return List.of(
                section("Business information",
                        field("Business name", b.getBusinessName()),
                        field("Business number", b.getBusinessNumber()),
                        field("Business category", b.getBusinessType() == null ? null : b.getBusinessType().getName()),
                        field("Date registered", b.getDateRegistered())),
                section("Owner and contact",
                        field("Owner name", b.getOwnerName()),
                        field("Phone number", b.getPhone()),
                        field("Email", b.getEmail()),
                        field("Address", b.getAddress())),
                section("Location", localGovernment(b.getLocalGovernment()), ward(b.getWard())));
    }
}
