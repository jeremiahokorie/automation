package com.automation.core.inspection.service.review;

import com.automation.core.health.model.ResearchEthicalApproval;
import com.automation.core.health.repository.ResearchEthicalApprovalRepository;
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
public class ResearchReviewMapper implements ApplicationReviewMapper<ResearchEthicalApproval> {

    private final ResearchEthicalApprovalRepository repository;

    @Override public Set<ServiceType> serviceTypes() { return Set.of(ServiceType.RESEARCH_ETHICS); }
    @Override public String label() { return ServiceType.RESEARCH_ETHICS.getLabel(); }
    @Override public Optional<ResearchEthicalApproval> linked(Inspection inspection) { return Optional.ofNullable(inspection.getResearchEthicalApproval()); }
    @Override public Optional<ResearchEthicalApproval> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(ResearchEthicalApproval r) {
        return new ReviewApplicant(text(r.getPrincipalInvestigator()), null, null);
    }

    @Override
    public List<ReviewSection> sections(ResearchEthicalApproval r) {
        return List.of(
                section("Research",
                        field("Project title", r.getProjectTitle()),
                        field("Principal investigator", r.getPrincipalInvestigator()),
                        field("Institution", r.getInstitution()),
                        field("Ethics board review date", r.getEthicsBoardReviewDate())),
                section("Where the research takes place", localGovernment(r.getLocalGovernment()), ward(r.getWard())));
    }
}
