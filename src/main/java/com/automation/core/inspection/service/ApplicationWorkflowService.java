package com.automation.core.inspection.service;

import com.automation.core.approval.service.ApprovalStepService;
import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.transport.model.CommercialVehicleLicence;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.GlobalException;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.payment.service.FeeService;
import com.automation.core.permit.enums.PermitAction;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.core.settings.enums.SignatoryKey;
import com.automation.core.settings.service.SignatoryService;
import com.automation.core.tracking.enums.ActionType;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.repository.ApplicationTrackingHistoryRepository;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.core.tracking.service.ApplicationTrackingService;
import com.automation.util.FileStorageUtil;
import com.automation.util.PermitUtil;
import com.automation.util.SecurityUtils;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The single path every payable application follows:
 * submitted (UNPAID) -> PAID -> reviewed by an officer -> approved by a super admin -> permit issued.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApplicationWorkflowService {

    private static final int VALIDITY_YEARS = 1;

    private final InspectionRepository inspectionRepository;
    private final ApplicationTrackingRepository trackingRepository;
    private final ApplicationTrackingHistoryRepository historyRepository;
    private final ApplicationTrackingService trackingService;
    private final ApplicationNotificationService notificationService;
    private final FeeService feeService;
    private final FileStorageUtil fileStorageUtil;
    private final BusinessRepository businessRepository;
    private final EnvironmentRepository environmentRepository;
    private final PermitRegistryService permitRegistry;
    private final SignatoryService signatories;
    private final ApprovalStepService approvalSteps;

    /**
     * Registers a saved application for tracking, saves its inspection as UNPAID and emails the applicant.
     *
     * @param inspection carries the link to the application plus its source service, applicant name and type
     * @param declaration the applicant's description and accepted declaration: call
     *                    {@code IndemnityDeclaration.accept(request)} before saving anything
     */
    @Transactional
    public ApplicationPaymentInfo open(ServiceType type, Long applicationId, User user, Inspection inspection, String email,
                                       ApplicationDeclaration declaration) {
        if (declaration == null) {
            throw new IllegalArgumentException("An application cannot be opened without the applicant's declaration");
        }
        String reference = trackingService.registerApplication(type.name(), applicationId, user, declaration);
        ApplicationTracking tracking = trackingRepository.findByTrackingReference(reference).orElseThrow();
        tracking.setPaymentStatus(PaymentStatus.UNPAID);
        trackingService.requestCitizenAction(reference, ActionType.PAYMENT, "Pay the application fee to start the review");

        if (inspection.getApprovalTotalLevels() != null) {
            approvalSteps.clear(inspection); // a renewal: the levels start again once it is paid
        }
        inspection.setRequestId(UUID.randomUUID());
        inspection.setStatus(Status.PENDING);
        inspection.setTrackingReference(reference);
        inspection.setPaymentStatus(PaymentStatus.UNPAID);
        inspection.setAssignedTo(null);
        inspection.setNotes(null);
        inspection.setDescription(declaration.getDescription());
        LocalDateTime now = LocalDateTime.now();
        inspection.setCreatedAt(now);
        inspection.setStageEnteredAt(now);
        inspectionRepository.save(inspection);

        notificationService.sendApplicationSubmittedEmail(
                email == null || email.isBlank() ? user.getEmail() : email,
                inspection.getApplicantName(), type.getLabel(), reference, LocalDate.now(), Status.PENDING.name());

        BigDecimal fee = feeService.findFee(type).orElse(null);
        return new ApplicationPaymentInfo(reference, type, fee, FeeService.CURRENCY, PaymentStatus.UNPAID);
    }

    /** Unlocks the application for review. Returns false if it was already paid. */
    @Transactional
    public boolean confirmPayment(String trackingReference, String paymentReference) {
        ApplicationTracking tracking = trackingRepository.findByTrackingReference(trackingReference).orElseThrow();
        if (tracking.getPaymentStatus() == PaymentStatus.PAID) {
            return false;
        }
        tracking.setPaymentStatus(PaymentStatus.PAID);
        trackingService.clearCitizenAction(trackingReference);
        trackingService.updateStatus(trackingReference, ApplicationStatus.PENDING, "PAYMENT_CONFIRMED", "System",
                "Payment " + paymentReference + " confirmed");

        Inspection inspection = inspectionRepository.findByTrackingReference(trackingReference).orElseThrow();
        inspection.setPaymentStatus(PaymentStatus.PAID);
        // Now pending approval: the wait is measured from payment, not submission
        inspection.setStageEnteredAt(LocalDateTime.now());
        markApplicationPaid(inspection);
        approvalSteps.start(inspection, tracking.getServiceId());
        return true;
    }

    /** Moves an application to a new status, enforcing payment, review and approval rules. */
    @Transactional
    public void changeStatus(Inspection inspection, Status newStatus, String officer, String comment) {
        if (inspection.getPaymentStatus() == PaymentStatus.UNPAID) {
            throw new ApiException(HttpStatus.PAYMENT_REQUIRED, "This application cannot be processed until the applicant has paid");
        }
        if (newStatus == Status.APPROVED && !SecurityUtils.isSuperAdmin()) {
            throw new AccessDeniedException(SecurityUtils.FINAL_APPROVAL_DENIED);
        }
        if (inspection.getApprovalTotalLevels() != null) {
            checkAgainstLevels(inspection, newStatus);
        }
        if (newStatus == Status.APPROVED) {
            if (inspection.getStatus() != Status.REVIEWED && inspection.getStatus() != Status.VERIFIED) {
                throw new ApiException(HttpStatus.CONFLICT, "An officer must review this application before it can be approved");
            }
        }

        decide(inspection, newStatus, officer, comment, newStatus.name());
    }

    /**
     * A decision at the current approval level. Approval activates the next level; after the last one the
     * application is REVIEWED and waits for final approval. Rejection ends it. The caller must hold the level's
     * role, must not be the applicant and must not have decided an earlier level.
     *
     * @param level the level the caller saw, so a stale screen cannot decide the next one
     */
    @Transactional
    public void decideLevel(Inspection inspection, Integer level, Status decision, String actorName, String comment) {
        if (!PendingApproval.isPaid(inspection)) {
            throw new ApiException(HttpStatus.PAYMENT_REQUIRED, "This application cannot be processed until the applicant has paid");
        }
        Integer current = inspection.getApprovalCurrentLevel();
        if (current == null || !PendingApproval.isPendingApproval(inspection)) {
            throw new ApiException(HttpStatus.CONFLICT, "This application is not waiting at an approval level");
        }
        if (!current.equals(level)) {
            throw new ApiException(HttpStatus.CONFLICT, "This application is now at level " + current + ". Reload it");
        }
        if (!SecurityUtils.hasRole(inspection.getApprovalCurrentRole())) {
            throw new AccessDeniedException("Your role cannot decide level " + current + " of this application");
        }
        String email = SecurityUtils.getCurrentUserEmail();
        if (findTracking(inspection).map(t -> t.getUser().getEmail()).filter(owner -> owner.equalsIgnoreCase(email)).isPresent()) {
            throw new AccessDeniedException("You cannot decide your own application");
        }
        if (approvalSteps.hasActed(inspection.getId(), email)) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already decided a level of this application");
        }
        String note = comment == null ? "" : comment.strip();
        if (note.length() > 500 || (decision == Status.REJECTED && note.isEmpty())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, note.isEmpty() ? "Give the reason for rejecting"
                    : "The comment must be 500 characters or fewer");
        }
        if (decision == Status.APPROVED) {
            boolean more = approvalSteps.approve(inspection, actorName, note);
            decide(inspection, more ? Status.UNDER_REVIEW : Status.REVIEWED, actorName, note, "LEVEL_" + current + "_APPROVED");
        } else {
            decide(inspection, Status.REJECTED, actorName, note, Status.REJECTED.name());
        }
    }

    /**
     * What the ordinary status change may do to an application with approval levels: final approval once they are
     * all given, or rejection or cancellation by the current level's role or a super admin.
     */
    private void checkAgainstLevels(Inspection inspection, Status newStatus) {
        if (newStatus != Status.APPROVED && newStatus != Status.REJECTED && newStatus != Status.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "This application moves through approval levels. Approve it at its level");
        }
        Integer current = inspection.getApprovalCurrentLevel();
        if (newStatus == Status.APPROVED && current != null) {
            throw new ApiException(HttpStatus.CONFLICT, "This application is waiting for level " + current + " of "
                    + inspection.getApprovalTotalLevels() + " (" + inspection.getApprovalCurrentLevelName() + ")");
        }
        if (newStatus != Status.APPROVED && !SecurityUtils.isSuperAdmin()
                && !SecurityUtils.hasRole(inspection.getApprovalCurrentRole())) {
            throw new AccessDeniedException("Only the current approval level or a super admin can reject this application");
        }
    }

    /**
     * A global admin decides a pending application in one step, skipping the officer review and any approval levels. Everything else is
     * as for a normal decision: the permit, the application record, tracking, the permit registry and the email.
     *
     * @param decision APPROVED or REJECTED
     * @param admin    the global admin's display name
     */
    @Transactional
    public void override(Inspection inspection, Status decision, String admin, String reason) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.OVERRIDE_DENIED);
        if (decision != Status.APPROVED && decision != Status.REJECTED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The decision must be APPROVED or REJECTED");
        }
        String why = checkOverrideReason(reason);
        if (!PendingApproval.isPaid(inspection)) {
            throw new ApiException(HttpStatus.PAYMENT_REQUIRED,
                    "This request has not been paid for, so it cannot be authorised or overridden");
        }
        if (!PendingApproval.isPendingApproval(inspection)) {
            throw new ApiException(HttpStatus.CONFLICT, "This application has already been decided");
        }

        Status before = inspection.getStatus();
        String comment = "Override: " + why;
        inspection.setOverriddenAt(LocalDateTime.now());
        inspection.setOverriddenBy(admin);
        inspection.setOverrideReason(why);
        decide(inspection, decision, admin, comment, "OVERRIDE_" + decision.name());
        log.info("{} overrode application {} ({}) from {} to {}", admin, inspection.getId(),
                inspection.getTrackingReference(), before, decision);
    }

    private static String checkOverrideReason(String reason) {
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Give the reason for overriding");
        }
        if (why.length() < 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Give the reason for overriding in at least 10 characters");
        }
        if (why.length() > 500) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The reason must be 500 characters or fewer");
        }
        return why;
    }

    /** Applies a decision once its rules are checked; {@code stage} is the tracking history entry's stage. */
    private void decide(Inspection inspection, Status newStatus, String officer, String comment, String stage) {
        LocalDateTime now = LocalDateTime.now();
        // A level approval keeps the chain running or has already ended it; these statuses end it early
        if (inspection.getApprovalCurrentLevel() != null && (newStatus == Status.APPROVED
                || newStatus == Status.REJECTED || newStatus == Status.CANCELLED)) {
            approvalSteps.close(inspection, newStatus, officer, comment);
        }
        inspection.setStatus(newStatus);
        inspection.setNotes(comment);
        inspection.setAssignedTo(officer);
        inspection.setUpdatedAt(now);
        inspection.setStageEnteredAt(now);

        String permitUrl = newStatus == Status.APPROVED ? issuePermit(inspection) : null;
        updateApplication(inspection, newStatus, comment, permitUrl);
        inspectionRepository.save(inspection);

        findTracking(inspection).ifPresentOrElse(tracking -> {
            if (permitUrl != null) {
                tracking.setPermitUrl(permitUrl);
            }
            trackingService.updateStatus(tracking.getTrackingReference(), toTrackingStatus(newStatus),
                    stage, officer, comment);
            if (newStatus == Status.APPROVED) {
                permitRegistry.recordIssued(tracking);
                notificationService.sendPermitEmail(tracking.getUser().getEmail(), inspection.getApplicantName(),
                        ServiceType.isKnown(tracking.getServiceId()) ? ServiceType.valueOf(tracking.getServiceId()).getLabel()
                                : "application", tracking.getTrackingReference(), PermitAction.ISSUED, null);
            }
        }, () -> log.warn("Inspection {} has no tracking record to update", inspection.getId()));
    }

    /**
     * The permit for an approved application. The PDF is rebuilt if its file is missing, because local
     * storage does not survive every deployment and older approvals never stored one.
     */
    @Transactional(readOnly = true)
    public Resource getPermit(String trackingReference, User user) {
        ApplicationTracking tracking = trackingService.getApprovedApplication(trackingReference, user);
        PermitStatus status = PermitRegistryService.statusOf(tracking);
        // A suspended or revoked permit is only served to staff, for their records, and is marked as such
        if (status != PermitStatus.ACTIVE && !SecurityUtils.canViewAllApplications()) {
            throw new AccessDeniedException("This permit has been " + status.name().toLowerCase());
        }
        Resource permit = Optional.ofNullable(tracking.getPermitUrl())
                .flatMap(fileStorageUtil::find)
                .orElseGet(() -> rebuildPermit(tracking));
        if (status == PermitStatus.ACTIVE) {
            return permit;
        }
        try {
            return new ByteArrayResource(PermitUtil.stamp(permit.getContentAsByteArray(), status.name()));
        } catch (IOException e) {
            log.warn("Could not mark permit {} as {}; serving it unmarked", trackingReference, status, e);
            return permit;
        }
    }

    /**
     * The newest permit of an application, first issue or renewal, with the same checks as {@link #getPermit}:
     * suspended and revoked permits are refused to applicants and stamped for staff, and a lost PDF is rebuilt.
     * Approvals from before tracking have no tracking record; for them the stored file is served.
     *
     * @param legacyPermitUrl the application's stored permit, or null if it is not approved
     */
    @Transactional(readOnly = true)
    public Resource getLatestPermit(ServiceType type, ServiceType renewal, Long applicationId, String legacyPermitUrl, User user) {
        return trackingRepository.findFirstByServiceIdInAndApplicationIdAndCurrentStatusOrderByCreatedAtDesc(
                        List.of(type.name(), renewal.name()), applicationId, ApplicationStatus.APPROVED)
                .map(tracking -> getPermit(tracking.getTrackingReference(), user))
                .orElseGet(() -> {
                    if (legacyPermitUrl == null) {
                        throw new ResourceNotFoundException("No permit has been issued for this application yet");
                    }
                    return fileStorageUtil.load(legacyPermitUrl);
                });
    }

    private Resource rebuildPermit(ApplicationTracking tracking) {
        LocalDate issuedOn = historyRepository.findByTrackingIdOrderByCreatedAtAsc(tracking.getId()).stream()
                .filter(entry -> entry.getStatus() == ApplicationStatus.APPROVED)
                .map(entry -> entry.getCreatedAt().toLocalDate())
                .reduce((first, last) -> last)
                .orElseGet(() -> tracking.getUpdatedAt().toLocalDate());
        return findInspection(tracking)
                .map(inspection -> generatePermit(inspection, tracking.getTrackingReference(), issuedOn))
                .map(ByteArrayResource::new)
                .orElseThrow(() -> new ResourceNotFoundException("No permit is available for this application"));
    }

    /** A renewal takes over the inspection's trackingReference, so earlier applications are matched by ID. */
    private Optional<Inspection> findInspection(ApplicationTracking tracking) {
        Optional<Inspection> inspection = inspectionRepository.findByTrackingReference(tracking.getTrackingReference());
        if (inspection.isPresent() || !ServiceType.isKnown(tracking.getServiceId())) {
            return inspection;
        }
        Long id = tracking.getApplicationId();
        return switch (ServiceType.valueOf(tracking.getServiceId())) {
            case COMMERCE_BUSINESS, COMMERCE_BUSINESS_RENEWAL ->
                    inspectionRepository.findFirstByBusinessRegistrationIdOrderByIdDesc(id);
            case BASEPA_ENV, BASEPA_ENV_RENEWAL -> inspectionRepository.findFirstByEnvironmentIdOrderByIdDesc(id);
            case SCHOOL_REG -> inspectionRepository.findFirstBySchoolRegistrationIdOrderByIdDesc(id);
            case LESSON_CENTRE_REG -> inspectionRepository.findFirstByLessonCentreRegistrationIdOrderByIdDesc(id);
            case HEALTH_FACILITY_REG -> inspectionRepository.findFirstByHealthFacilityRegistrationIdOrderByIdDesc(id);
            case RESEARCH_ETHICS -> inspectionRepository.findFirstByResearchEthicalApprovalIdOrderByIdDesc(id);
            case LANDS_CUSTOMARY -> inspectionRepository.findFirstByCustomaryAllocationApplicationIdOrderByIdDesc(id);
            case LANDS_STATUTORY -> inspectionRepository.findFirstByStatutoryAllocationApplicationIdOrderByIdDesc(id);
            case TRANSPORT_VEHICLE_LICENCE, TRANSPORT_VEHICLE_LICENCE_RENEWAL ->
                    inspectionRepository.findFirstByCommercialVehicleLicenceIdOrderByIdDesc(id);
            case DEMAND_NOTICE -> Optional.empty(); // never an application
        };
    }

    /** Records created before trackingReference existed are matched by service and application ID. */
    private Optional<ApplicationTracking> findTracking(Inspection inspection) {
        if (inspection.getTrackingReference() != null) {
            return trackingRepository.findByTrackingReference(inspection.getTrackingReference());
        }
        ServiceType type;
        Long id;
        if (inspection.getBusinessRegistration() != null) {
            type = ServiceType.COMMERCE_BUSINESS;
            id = inspection.getBusinessRegistration().getId();
        } else if (inspection.getEnvironment() != null) {
            type = ServiceType.BASEPA_ENV;
            id = inspection.getEnvironment().getId();
        } else if (inspection.getSchoolRegistration() != null) {
            type = ServiceType.SCHOOL_REG;
            id = inspection.getSchoolRegistration().getId();
        } else if (inspection.getLessonCentreRegistration() != null) {
            type = ServiceType.LESSON_CENTRE_REG;
            id = inspection.getLessonCentreRegistration().getId();
        } else if (inspection.getHealthFacilityRegistration() != null) {
            type = ServiceType.HEALTH_FACILITY_REG;
            id = inspection.getHealthFacilityRegistration().getId();
        } else if (inspection.getCustomaryAllocationApplication() != null) {
            type = ServiceType.LANDS_CUSTOMARY;
            id = inspection.getCustomaryAllocationApplication().getId();
        } else if (inspection.getStatutoryAllocationApplication() != null) {
            type = ServiceType.LANDS_STATUTORY;
            id = inspection.getStatutoryAllocationApplication().getId();
        } else if (inspection.getCommercialVehicleLicence() != null) {
            type = ServiceType.TRANSPORT_VEHICLE_LICENCE;
            id = inspection.getCommercialVehicleLicence().getId();
        } else {
            return Optional.empty();
        }
        return trackingRepository.findFirstByServiceIdAndApplicationIdOrderByCreatedAtDesc(type.name(), id);
    }

    private void markApplicationPaid(Inspection inspection) {
        if (inspection.getBusinessRegistration() != null) {
            inspection.getBusinessRegistration().setIsPayed(true);
        } else if (inspection.getEnvironment() != null) {
            inspection.getEnvironment().setIsPayed(true);
        } else if (inspection.getCustomaryAllocationApplication() != null) {
            inspection.getCustomaryAllocationApplication().setIsPayed(true);
        } else if (inspection.getStatutoryAllocationApplication() != null) {
            inspection.getStatutoryAllocationApplication().setIsPayed(true);
        } else if (inspection.getCommercialVehicleLicence() != null) {
            inspection.getCommercialVehicleLicence().setIsPayed(true);
        }
    }

    /** The linked entities are managed, so changes are written when the transaction commits. */
    private void updateApplication(Inspection inspection, Status status, String comment, String permitUrl) {
        LocalDateTime now = LocalDateTime.now();
        boolean approved = status == Status.APPROVED;

        if (inspection.getBusinessRegistration() != null) {
            BusinessRegistration business = inspection.getBusinessRegistration();
            business.setStatus(status);
            business.setComment(comment);
            if (approved) {
                business.setRenewalDate(now.toLocalDate());
                business.setExpiresAt(now.plusYears(VALIDITY_YEARS));
                business.setPermitUrl(permitUrl);
                business.setPermitGeneratedDate(now);
            }
            businessRepository.save(business);
        } else if (inspection.getEnvironment() != null) {
            EnvironmentApplication environment = inspection.getEnvironment();
            environment.setStatus(status);
            environment.setComment(comment);
            if (approved) {
                environment.setApprovalDate(now.toLocalDate());
                environment.setExpiresAt(now.plusYears(VALIDITY_YEARS));
                environment.setPermitUrl(permitUrl);
                environment.setPermitGeneratedDate(now);
            } else if (status == Status.REJECTED) {
                environment.setRejectionDate(now.toLocalDate());
            }
            environmentRepository.save(environment);
        } else if (inspection.getSchoolRegistration() != null) {
            var school = inspection.getSchoolRegistration();
            school.setStatus(status);
            if (approved) {
                school.setPermitUrl(permitUrl);
                school.setPermitGeneratedDate(now);
            }
        } else if (inspection.getLessonCentreRegistration() != null) {
            var centre = inspection.getLessonCentreRegistration();
            centre.setStatus(status);
            if (approved) {
                centre.setPermitUrl(permitUrl);
                centre.setPermitGeneratedDate(now);
            }
        } else if (inspection.getHealthFacilityRegistration() != null) {
            var facility = inspection.getHealthFacilityRegistration();
            facility.setStatus(status);
            if (approved) {
                facility.setPermitUrl(permitUrl);
                facility.setPermitGeneratedDate(now);
            }
        } else if (inspection.getResearchEthicalApproval() != null) {
            var research = inspection.getResearchEthicalApproval();
            research.setStatus(status);
            if (approved) {
                research.setPermitUrl(permitUrl);
            }
        } else if (inspection.getCustomaryAllocationApplication() != null) {
            inspection.getCustomaryAllocationApplication().setStatus(status);
        } else if (inspection.getStatutoryAllocationApplication() != null) {
            inspection.getStatutoryAllocationApplication().setStatus(status);
        } else if (inspection.getCommercialVehicleLicence() != null) {
            CommercialVehicleLicence licence = inspection.getCommercialVehicleLicence();
            licence.setStatus(status);
            licence.setComment(comment);
            if (approved) {
                if (licence.getLicenceNumber() == null) {
                    licence.setLicenceNumber(CommercialVehicleLicence.licenceNumberFor(licence.getId()));
                }
                licence.setApprovalDate(now.toLocalDate());
                licence.setRejectionDate(null);
                licence.setExpiresAt(now.plusYears(VALIDITY_YEARS));
                licence.setPermitUrl(permitUrl);
                licence.setPermitGeneratedDate(now);
            } else if (status == Status.REJECTED) {
                licence.setRejectionDate(now.toLocalDate());
            }
        }
    }

    /** Generates and stores the permit PDF. Returns null for standalone inspections, which have no application. */
    private String issuePermit(Inspection inspection) {
        byte[] pdf = generatePermit(inspection, inspection.getTrackingReference(), LocalDate.now());
        if (pdf == null) {
            return null;
        }
        try {
            return fileStorageUtil.store(pdf, "permit_" + inspection.getId() + "_" + UUID.randomUUID() + ".pdf");
        } catch (IOException e) {
            log.error("Could not store permit for inspection {}", inspection.getId(), e);
            throw new GlobalException("Failed to generate and store the permit");
        }
    }

    private byte[] generatePermit(Inspection inspection, String reference, LocalDate issuedOn) {
        if (inspection.getBusinessRegistration() != null) {
            return PermitUtil.generateBusinessPremisesPermit(inspection.getBusinessRegistration(), reference, issuedOn,
                    signatories.signatureFor(SignatoryKey.COMMERCE));
        }
        if (inspection.getEnvironment() != null) {
            return PermitUtil.generateEnvironmentPermit(inspection.getEnvironment(), reference, issuedOn,
                    signatories.signatureFor(SignatoryKey.ENVIRONMENT));
        }
        return generateOtherPermit(inspection, reference, issuedOn);
    }

    /**
     * A licence signed by the ministry's signatory. The signatory is read now, each time a PDF is generated (on
     * approval, or when a lost PDF is rebuilt), so later changes show on every permit generated after them; PDFs
     * already generated are not changed, as nothing about the signatory is stored with them.
     */
    private byte[] licence(String ministry, String title, String reference, String holder, String statement,
                           Map<String, String> details, LocalDate issuedOn) {
        return PermitUtil.generateLicence(ministry, title, reference, holder, statement, details, issuedOn,
                signatories.signatureForMinistry(ministry));
    }

    /** Applications made before the location was collected have none: leave the rows out rather than print N/A. */
    private static void putLocation(Map<String, String> details, Ward ward, LocalGovernment lga) {
        if (ward != null) {
            details.put("Ward", ward.getName());
        }
        if (lga != null) {
            details.put("Local Government Area", lga.getName());
        }
    }

    private byte[] generateOtherPermit(Inspection inspection, String reference, LocalDate issuedOn) {
        Map<String, String> details = new LinkedHashMap<>();

        if (inspection.getSchoolRegistration() != null) {
            var school = inspection.getSchoolRegistration();
            details.put("School Type", school.getSchoolType());
            details.put("Proprietor", school.getOwnerName());
            details.put("Address", school.getAddress());
            putLocation(details, school.getWard(), school.getLocalGovernment());
            return licence("ABIA STATE MINISTRY OF EDUCATION", "SCHOOL REGISTRATION LICENCE", reference,
                    school.getSchoolName(),
                    "is registered with the Abia State Ministry of Education and licensed to operate as a school, "
                            + "subject to the laws and regulations governing education in Abia State.",
                    details, issuedOn);
        }
        if (inspection.getLessonCentreRegistration() != null) {
            var centre = inspection.getLessonCentreRegistration();
            details.put("Specialization", centre.getSubjectSpecialization());
            details.put("Proprietor", centre.getOwnerName());
            details.put("Address", centre.getAddress());
            putLocation(details, centre.getWard(), centre.getLocalGovernment());
            return licence("ABIA STATE MINISTRY OF EDUCATION", "LESSON CENTRE LICENCE", reference,
                    centre.getCentreName(),
                    "is registered with the Abia State Ministry of Education and licensed to operate as a lesson centre, "
                            + "subject to the laws and regulations governing education in Abia State.",
                    details, issuedOn);
        }
        if (inspection.getHealthFacilityRegistration() != null) {
            var facility = inspection.getHealthFacilityRegistration();
            details.put("Facility Type", facility.getFacilityType());
            details.put("Owner", facility.getOwnerName());
            details.put("Address", facility.getAddress());
            putLocation(details, facility.getWard(), facility.getLocalGovernment());
            return licence("ABIA STATE MINISTRY OF HEALTH", "HEALTH FACILITY LICENCE", reference,
                    facility.getFacilityName(),
                    "is registered with the Abia State Ministry of Health and licensed to operate as a health facility, "
                            + "subject to the laws and regulations governing health care in Abia State.",
                    details, issuedOn);
        }
        if (inspection.getResearchEthicalApproval() != null) {
            var research = inspection.getResearchEthicalApproval();
            details.put("Principal Investigator", research.getPrincipalInvestigator());
            details.put("Institution", research.getInstitution());
            putLocation(details, research.getWard(), research.getLocalGovernment());
            return licence("ABIA STATE MINISTRY OF HEALTH", "RESEARCH ETHICAL APPROVAL", reference,
                    research.getProjectTitle(),
                    "has received ethical approval from the Abia State Ministry of Health and may be conducted "
                            + "as described in the approved protocol.",
                    details, issuedOn);
        }
        if (inspection.getCustomaryAllocationApplication() != null) {
            var land = inspection.getCustomaryAllocationApplication();
            details.put("Purpose", land.getLandPurpose());
            details.put("Land Location", land.getExistingLandLocation());
            details.put("Local Government Area", land.getLga());
            return licence("ABIA STATE MINISTRY OF LANDS", "CUSTOMARY LAND ALLOCATION APPROVAL", reference,
                    inspection.getApplicantName(),
                    "has been granted customary land allocation approval by the Abia State Ministry of Lands "
                            + "for the land described below.",
                    details, issuedOn);
        }
        if (inspection.getStatutoryAllocationApplication() != null) {
            var land = inspection.getStatutoryAllocationApplication();
            details.put("Application Number", land.getApplicationNo());
            details.put("Plot Type", land.getPlotType());
            details.put("Local Government Area", land.getLga());
            return licence("ABIA STATE MINISTRY OF LANDS", "STATUTORY LAND ALLOCATION APPROVAL", reference,
                    inspection.getApplicantName(),
                    "has been granted statutory land allocation approval by the Abia State Ministry of Lands "
                            + "for the plot described below.",
                    details, issuedOn);
        }
        if (inspection.getCommercialVehicleLicence() != null) {
            var vehicle = inspection.getCommercialVehicleLicence();
            // The number is set on first approval, after the PDF is made, so it is derived the same way here
            details.put("Licence Number", vehicle.getLicenceNumber() != null ? vehicle.getLicenceNumber()
                    : CommercialVehicleLicence.licenceNumberFor(vehicle.getId()));
            details.put("Plate Number", vehicle.getPlateNumber());
            details.put("Vehicle", vehicle.getMake() + " " + vehicle.getModel() + " (" + vehicle.getYearOfManufacture() + ")");
            details.put("Category", vehicle.getVehicleCategory() == null ? null : vehicle.getVehicleCategory().name());
            details.put("Chassis Number", vehicle.getChassisNumber());
            if (vehicle.getRoute() != null) {
                details.put("Route", vehicle.getRoute());
            }
            if (vehicle.getMotorPark() != null) {
                details.put("Motor Park", vehicle.getMotorPark());
            }
            putLocation(details, vehicle.getWard(), vehicle.getLocalGovernment());
            details.put("Valid Until", issuedOn.plusYears(VALIDITY_YEARS).toString());
            return licence("ABIA STATE MINISTRY OF TRANSPORTATION", "COMMERCIAL VEHICLE LICENCE", reference,
                    vehicle.getOwnerName(),
                    "is licensed by the Abia State Ministry of Transportation to operate the vehicle described below for "
                            + "the carriage of passengers or goods for hire, subject to the laws and regulations "
                            + "governing road transport in Abia State.",
                    details, issuedOn);
        }
        return null;
    }

    private ApplicationStatus toTrackingStatus(Status status) {
        return switch (status) {
            case PENDING -> ApplicationStatus.PENDING;
            case UNDER_REVIEW, REVIEWED, VERIFIED -> ApplicationStatus.IN_REVIEW;
            case APPROVED -> ApplicationStatus.APPROVED;
            case REJECTED -> ApplicationStatus.REJECTED;
            case CANCELLED -> ApplicationStatus.CANCELLED;
        };
    }
}
