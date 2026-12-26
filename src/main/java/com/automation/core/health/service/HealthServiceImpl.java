package com.automation.core.health.service;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.declaration.model.IndemnityDeclaration;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.health.dto.request.HealthFacilityRegistrationRequest;
import com.automation.core.health.dto.request.ResearchEthicalApprovalRequest;
import com.automation.core.health.dto.response.HealthRegistrationResponse;
import com.automation.core.health.dto.response.HealthSummaryResponse;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.service.LocationResolver;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.health.model.HealthFacility;
import com.automation.core.health.model.ResearchEthicalApproval;
import com.automation.core.health.repository.HealthFacilityRegistrationRepository;
import com.automation.core.health.repository.ResearchEthicalApprovalRepository;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.util.enums.Status;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class HealthServiceImpl implements HealthService {

    private final HealthFacilityRegistrationRepository facilityRepository;
    private final ResearchEthicalApprovalRepository researchRepository;
    private final UserRepository userRepository;
    private final InspectionRepository inspectionRepository;
    private final ApplicationWorkflowService workflowService;
    private final LocationResolver locationResolver;

    @Override
    @Transactional
    public HealthRegistrationResponse registerFacility(HealthFacilityRegistrationRequest request) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(request);
        // Checked first: a wrong choice is the applicant's to fix, not "a system error" from the catch below
        LocationResolver.Location location = locationResolver.require(request.getLocalGovernmentId(), request.getWardId(), "the facility");
        try {
            HealthFacility facility = HealthFacility.builder()
                    .facilityName(request.getFacilityName())
                    .facilityType(request.getFacilityType())
                    .address(request.getAddress())
                    .phone(request.getPhone())
                    .email(request.getEmail())
                    .ownerName(request.getOwnerName())
                    .localGovernment(location.localGovernment())
                    .ward(location.ward())
                    .createdBy(getCurrentUser())
                    .status(Status.PENDING)
                    .build();

            facility = facilityRepository.save(facility);

            Inspection inspection = new Inspection();
            inspection.setSourceService("HEALTH");
            inspection.setApplicantName(facility.getFacilityName());
            inspection.setApplicationType("HEALTH_FACILITY");
            inspection.setHealthFacilityRegistration(facility);
            ApplicationPaymentInfo payment = workflowService.open(ServiceType.HEALTH_FACILITY_REG,
                    facility.getId(), facility.getCreatedBy(), inspection, facility.getEmail(), declaration);
            HealthRegistrationResponse response = mapToResponse(facility);
            response.setPayment(payment);
            return response;

        } catch (Exception e) {
            log.error("Error occurred while registering health facility: {}", e.getMessage(), e);
            throw new RuntimeException("Submission failed due to a system error. Please try again later.");
        }
    }

    @Override
    @Transactional
    public HealthRegistrationResponse registerResearch(ResearchEthicalApprovalRequest request) {
//        log.info("Registering research ethical approval: {} by user: {}", request.getProjectTitle(), user != null ? user.getId() : "unknown");
//
//        if (user == null) {
//            log.error("Registration failed: Authenticated user is null");
//            throw new RuntimeException("User authentication is required for registration");
//        }

        ApplicationDeclaration declaration = IndemnityDeclaration.accept(request);
        // Optional: a study can cover more than one area
        LocationResolver.Location location = locationResolver.optional(request.getLocalGovernmentId(), request.getWardId(), "the research site");
        try {
            ResearchEthicalApproval research = ResearchEthicalApproval.builder()
                    .projectTitle(request.getProjectTitle())
                    .principalInvestigator(request.getPrincipalInvestigator())
                    .institution(request.getInstitution())
                    .localGovernment(location.localGovernment())
                    .ward(location.ward())
                    .createdBy(getCurrentUser())
                    .status(Status.PENDING)
                    .build();

            research = researchRepository.save(research);

            Inspection inspection = new Inspection();
            inspection.setSourceService("HEALTH");
            inspection.setApplicantName(research.getPrincipalInvestigator());
            inspection.setApplicationType("RESEARCH_ETHICS");
            inspection.setResearchEthicalApproval(research);
            ApplicationPaymentInfo payment = workflowService.open(ServiceType.RESEARCH_ETHICS,
                    research.getId(), research.getCreatedBy(), inspection, null, declaration);

            HealthRegistrationResponse response = mapToResponse(research);
            response.setPayment(payment);
            return response;
        } catch (Exception e) {
            log.error("Error occurred while registering research approval: {}", e.getMessage(), e);
            throw new RuntimeException("Submission failed due to a system error. Please try again later.");
        }
    }

    @Override
    @Transactional
    public void updateFacilityStatus(Long id, Status status, String officer, String comment) {
        Inspection inspection = inspectionRepository.findFirstByHealthFacilityRegistrationIdOrderByIdDesc(id)
                .orElseThrow(() -> new ResourceNotFoundException("No inspection exists for this facility"));
        workflowService.changeStatus(inspection, status, officer, comment);
    }

    @Override
    public Page<HealthRegistrationResponse> getFacilities(int page, int size, String sortBy, String sortDir, Status status) {
        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name()) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        if (SecurityUtils.canViewAllApplications()) {
            if (status != null) {
                return facilityRepository.findAllByStatus(status, pageable).map(this::mapToResponse);
            }
            return facilityRepository.findAll(pageable).map(this::mapToResponse);
        } else {
            User currentUser = getCurrentUser();
            if (status != null) {
                return facilityRepository.findByStatusAndCreatedBy(status, currentUser, pageable).map(this::mapToResponse);
            }
            return facilityRepository.findByCreatedBy(currentUser, pageable).map(this::mapToResponse);
        }
    }

    @Override
    public Page<HealthRegistrationResponse> getResearchApplications(int page, int size, String sortBy, String sortDir, Status status) {
        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name()) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        if (SecurityUtils.canViewAllApplications()) {
            if (status != null) {
                return researchRepository.findAllByStatus(status, pageable).map(this::mapToResponse);
            }
            return researchRepository.findAll(pageable).map(this::mapToResponse);
        } else {
            User currentUser = getCurrentUser();
            if (status != null) {
                return researchRepository.findByStatusAndCreatedBy(status, currentUser, pageable).map(this::mapToResponse);
            }
            return researchRepository.findByCreatedBy(currentUser, pageable).map(this::mapToResponse);
        }
    }

    @Override
    public HealthSummaryResponse getHealthSummary() {
        User currentUser = getCurrentUser();
        boolean isAdmin = SecurityUtils.canViewAllApplications();

        long totalFacilities = isAdmin ? facilityRepository.count() : facilityRepository.countByCreatedBy(currentUser);
        long totalResearch = isAdmin ? researchRepository.count() : researchRepository.countByCreatedBy(currentUser);

        long pending = (isAdmin ? facilityRepository.countByStatus(Status.PENDING) : facilityRepository.countByStatusAndCreatedBy(Status.PENDING, currentUser))
                     + (isAdmin ? researchRepository.countByStatus(Status.PENDING) : researchRepository.countByStatusAndCreatedBy(Status.PENDING, currentUser));

        long approved = (isAdmin ? facilityRepository.countByStatus(Status.APPROVED) : facilityRepository.countByStatusAndCreatedBy(Status.APPROVED, currentUser))
                      + (isAdmin ? researchRepository.countByStatus(Status.APPROVED) : researchRepository.countByStatusAndCreatedBy(Status.APPROVED, currentUser));

        long rejected = (isAdmin ? facilityRepository.countByStatus(Status.REJECTED) : facilityRepository.countByStatusAndCreatedBy(Status.REJECTED, currentUser))
                      + (isAdmin ? researchRepository.countByStatus(Status.REJECTED) : researchRepository.countByStatusAndCreatedBy(Status.REJECTED, currentUser));

        return HealthSummaryResponse.builder()
                .totalRegistered(totalFacilities + totalResearch)
                .pending(pending)
                .approved(approved)
                .rejected(rejected)
                .build();
    }

    private HealthRegistrationResponse mapToResponse(HealthFacility facility) {
        HealthRegistrationResponse response = new HealthRegistrationResponse();
        response.setId(facility.getId());
        response.setFacilityName(facility.getFacilityName());
        response.setFacilityType(facility.getFacilityType());
        response.setAddress(facility.getAddress());
        response.setPhone(facility.getPhone());
        response.setEmail(facility.getEmail());
        response.setOwnerName(facility.getOwnerName());
        response.setStatus(facility.getStatus().name());
        response.setPermitUrl(facility.getPermitUrl());
        response.setCreatedAt(facility.getCreatedAt());
        setLocation(response, facility.getLocalGovernment(), facility.getWard());
        return response;
    }

    private HealthRegistrationResponse mapToResponse(ResearchEthicalApproval research) {
        HealthRegistrationResponse response = new HealthRegistrationResponse();
        response.setId(research.getId());
        response.setFacilityName(research.getProjectTitle());
        response.setFacilityType("Research");
        response.setAddress(research.getInstitution());
        response.setStatus(research.getStatus().name());
        response.setPermitUrl(research.getPermitUrl());
        response.setCreatedAt(research.getCreatedAt());
        setLocation(response, research.getLocalGovernment(), research.getWard());
        return response;
    }

    private static void setLocation(HealthRegistrationResponse response, LocalGovernment lga, Ward ward) {
        response.setLocalGovernmentId(lga == null ? null : lga.getId());
        response.setLocalGovernmentName(lga == null ? null : lga.getName());
        response.setWardId(ward == null ? null : ward.getId());
        response.setWardName(ward == null ? null : ward.getName());
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext()
                .getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
