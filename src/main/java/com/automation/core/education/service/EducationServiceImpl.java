package com.automation.core.education.service;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.declaration.model.IndemnityDeclaration;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import com.automation.core.education.dto.request.LessonCentreRegistrationRequest;
import com.automation.core.education.dto.request.SchoolRegistrationRequest;
import com.automation.core.education.dto.response.EducationRegistrationResponse;
import com.automation.core.education.dto.response.EducationSummaryResponse;
import com.automation.core.education.model.LessonCentre;
import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.education.repository.LessonCentreRegistrationRepository;
import com.automation.core.education.repository.SchoolRegistrationRepository;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.service.LocationResolver;
import com.automation.core.global.repository.UserRepository;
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
public class EducationServiceImpl implements EducationService {

    private final SchoolRegistrationRepository schoolRepository;
    private final LessonCentreRegistrationRepository lessonCentreRepository;
    private final UserRepository userRepository;
    private final InspectionRepository inspectionRepository;
    private final ApplicationWorkflowService workflowService;
    private final LocationResolver locationResolver;

    @Override
    @Transactional
    public EducationRegistrationResponse registerSchool(SchoolRegistrationRequest request) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(request);
        // Checked first: a wrong choice is the applicant's to fix, not "a system error" from the catch below
        LocationResolver.Location location = locationResolver.require(request.getLocalGovernmentId(), request.getWardId(), "the school");
        try {
            SchoolRegistration school = SchoolRegistration.builder()
                    .schoolName(request.getSchoolName())
                    .schoolType(request.getSchoolType())
                    .address(request.getAddress())
                    .phone(request.getPhone())
                    .email(request.getEmail())
                    .ownerName(request.getOwnerName())
                    .localGovernment(location.localGovernment())
                    .ward(location.ward())
                    .createdBy(getCurrentUser())
                    .status(Status.PENDING)
                    .build();

            school = schoolRepository.save(school);

            Inspection inspection = new Inspection();
            inspection.setSourceService("EDUCATION");
            inspection.setApplicantName(school.getSchoolName());
            inspection.setApplicationType("SCHOOL");
            inspection.setSchoolRegistration(school);
            ApplicationPaymentInfo payment = workflowService.open(ServiceType.SCHOOL_REG,
                    school.getId(), school.getCreatedBy(), inspection, school.getEmail(), declaration);
            EducationRegistrationResponse response = mapToResponse(school);
            response.setPayment(payment);
            return response;

        } catch (Exception e) {
            log.error("Error occurred while registering school facility: {}", e.getMessage(), e);
            throw new RuntimeException("Submission failed due to a system error. Please try again later.");
        }
    }

    @Override
    @Transactional
    public EducationRegistrationResponse registerLessonCentre(LessonCentreRegistrationRequest request) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(request);
        LocationResolver.Location location = locationResolver.require(request.getLocalGovernmentId(), request.getWardId(), "the lesson centre");
        LessonCentre centre = LessonCentre.builder()
                .centreName(request.getCentreName())
                .subjectSpecialization(request.getSubjectSpecialization())
                .address(request.getAddress())
                .phone(request.getPhone())
                .email(request.getEmail())
                .ownerName(request.getOwnerName())
                .localGovernment(location.localGovernment())
                .ward(location.ward())
                .createdBy(getCurrentUser())
                .status(Status.PENDING)
                .build();

        centre = lessonCentreRepository.save(centre);

        Inspection inspection = new Inspection();
        inspection.setSourceService("EDUCATION");
        inspection.setApplicantName(centre.getCentreName());
        inspection.setApplicationType("LESSON_CENTRE");
        inspection.setLessonCentreRegistration(centre);
        ApplicationPaymentInfo payment = workflowService.open(ServiceType.LESSON_CENTRE_REG,
                centre.getId(), centre.getCreatedBy(), inspection, centre.getEmail(), declaration);

        EducationRegistrationResponse response = mapToResponse(centre);
        response.setPayment(payment);
        return response;
    }

    @Override
    @Transactional
    public void updateSchoolStatus(Long id, Status status, String officer, String comment) {
        Inspection inspection = inspectionRepository.findFirstBySchoolRegistrationIdOrderByIdDesc(id)
                .orElseThrow(() -> new ResourceNotFoundException("No inspection exists for this school"));
        workflowService.changeStatus(inspection, status, officer, comment);
    }

    @Override
    public Page<EducationRegistrationResponse> getSchools(int page, int size, String sortBy, String sortDir, Status status) {
        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name()) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        if (SecurityUtils.canViewAllApplications()) {
            if (status != null) {
                return schoolRepository.findAllByStatus(status, pageable).map(this::mapToResponse);
            }
            return schoolRepository.findAll(pageable).map(this::mapToResponse);
        } else {
            User currentUser = getCurrentUser();
            if (status != null) {
                return schoolRepository.findByStatusAndCreatedBy(status, currentUser, pageable).map(this::mapToResponse);
            }
            return schoolRepository.findByCreatedBy(currentUser, pageable).map(this::mapToResponse);
        }
    }

    @Override
    public Page<EducationRegistrationResponse> getLessonCentres(int page, int size, String sortBy, String sortDir, Status status) {
        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name()) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        if (SecurityUtils.canViewAllApplications()) {
            if (status != null) {
                return lessonCentreRepository.findAllByStatus(status, pageable).map(this::mapToResponse);
            }
            return lessonCentreRepository.findAll(pageable).map(this::mapToResponse);
        } else {
            User currentUser = getCurrentUser();
            if (status != null) {
                return lessonCentreRepository.findByStatusAndCreatedBy(status, currentUser, pageable).map(this::mapToResponse);
            }
            return lessonCentreRepository.findByCreatedBy(currentUser, pageable).map(this::mapToResponse);
        }
    }

    @Override
    public EducationSummaryResponse getEducationSummary() {
        User currentUser = getCurrentUser();
        boolean isAdmin = SecurityUtils.canViewAllApplications();

        long totalSchools = isAdmin ? schoolRepository.count() : schoolRepository.countByCreatedBy(currentUser);
        long totalCentres = isAdmin ? lessonCentreRepository.count() : lessonCentreRepository.countByCreatedBy(currentUser);

        long pending = (isAdmin ? schoolRepository.countByStatus(Status.PENDING) : schoolRepository.countByStatusAndCreatedBy(Status.PENDING, currentUser))
                     + (isAdmin ? lessonCentreRepository.countByStatus(Status.PENDING) : lessonCentreRepository.countByStatusAndCreatedBy(Status.PENDING, currentUser));

        long approved = (isAdmin ? schoolRepository.countByStatus(Status.APPROVED) : schoolRepository.countByStatusAndCreatedBy(Status.APPROVED, currentUser))
                      + (isAdmin ? lessonCentreRepository.countByStatus(Status.APPROVED) : lessonCentreRepository.countByStatusAndCreatedBy(Status.APPROVED, currentUser));

        long rejected = (isAdmin ? schoolRepository.countByStatus(Status.REJECTED) : schoolRepository.countByStatusAndCreatedBy(Status.REJECTED, currentUser))
                      + (isAdmin ? lessonCentreRepository.countByStatus(Status.REJECTED) : lessonCentreRepository.countByStatusAndCreatedBy(Status.REJECTED, currentUser));

        return EducationSummaryResponse.builder()
                .totalRegistered(totalSchools + totalCentres)
                .pending(pending)
                .approved(approved)
                .rejected(rejected)
                .build();
    }

    private EducationRegistrationResponse mapToResponse(SchoolRegistration school) {
        EducationRegistrationResponse response = new EducationRegistrationResponse();
        response.setId(school.getId());
        response.setName(school.getSchoolName());
        response.setType(school.getSchoolType());
        response.setAddress(school.getAddress());
        response.setPhone(school.getPhone());
        response.setEmail(school.getEmail());
        response.setOwnerName(school.getOwnerName());
        response.setStatus(school.getStatus().name());
        response.setPermitUrl(school.getPermitUrl());
        response.setCreatedAt(school.getCreatedAt());
        setLocation(response, school.getLocalGovernment(), school.getWard());
        return response;
    }

    private EducationRegistrationResponse mapToResponse(LessonCentre centre) {
        EducationRegistrationResponse response = new EducationRegistrationResponse();
        response.setId(centre.getId());
        response.setName(centre.getCentreName());
        response.setType(centre.getSubjectSpecialization());
        response.setAddress(centre.getAddress());
        response.setPhone(centre.getPhone());
        response.setEmail(centre.getEmail());
        response.setOwnerName(centre.getOwnerName());
        response.setStatus(centre.getStatus().name());
        response.setPermitUrl(centre.getPermitUrl());
        response.setCreatedAt(centre.getCreatedAt());
        setLocation(response, centre.getLocalGovernment(), centre.getWard());
        return response;
    }

    private static void setLocation(EducationRegistrationResponse response, LocalGovernment lga, Ward ward) {
        response.setLocalGovernmentId(lga == null ? null : lga.getId());
        response.setLocalGovernmentName(lga == null ? null : lga.getName());
        response.setWardId(ward == null ? null : ward.getId());
        response.setWardName(ward == null ? null : ward.getName());
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
