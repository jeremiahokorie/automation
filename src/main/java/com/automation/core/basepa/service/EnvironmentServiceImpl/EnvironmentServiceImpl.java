package com.automation.core.basepa.service.EnvironmentServiceImpl;

import org.springframework.transaction.annotation.Transactional;
import com.automation.util.SecurityUtils;
import com.automation.core.global.exception.ApiException;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import com.automation.core.basepa.dto.request.ApprovalRequest;
import com.automation.core.basepa.dto.request.EnvironmentRequest;
import com.automation.core.basepa.dto.request.PermitRenewRequest;
import com.automation.core.basepa.dto.response.ApprovalResponse;
import com.automation.core.basepa.dto.response.EnvironmentResponse;
import com.automation.core.basepa.dto.response.EnvironmentSummaryResponse;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.basepa.service.EnvironmentService.EnvironmentService;
import com.automation.core.commerce.dto.request.ApprovalandRejectRequest;
import com.automation.core.commerce.dto.request.BusinessRenewalRequest;
import com.automation.core.commerce.dto.response.ApprovalandRejectResponse;
import com.automation.core.commerce.dto.response.BusinessRegistrationResponse;
import com.automation.core.commerce.dto.response.BusinessRenewalResponse;
import com.automation.core.commerce.dto.response.BusinessSummaryResponse;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.util.enums.PermitType;
import com.automation.util.enums.SourceOfWaste;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
@Slf4j
public class EnvironmentServiceImpl implements EnvironmentService {
    private final EnvironmentRepository environmentRepository;
    private final InspectionRepository inspectionRepository;
    private final UserRepository userRepository;
    private final ApplicationWorkflowService workflowService;

    @Override
    @Transactional
    public EnvironmentResponse apply(EnvironmentRequest environmentRequest) {
        EnvironmentApplication appyPermit = environmentRepository.findByemail(environmentRequest.getEmail());

        if (appyPermit != null) { throw new ResourceNotFoundException("Resource Not Found"); }
        appyPermit = new EnvironmentApplication();
        appyPermit.setEmail(environmentRequest.getEmail());
        appyPermit.setAddress(environmentRequest.getAddress());
        appyPermit.setApplicationDate(LocalDate.now());
        appyPermit.setContactPerson(environmentRequest.getContactPerson());
        appyPermit.setApplicantName(environmentRequest.getApplicantName());
        appyPermit.setFacilityAddress(environmentRequest.getFacilityAddress());
        appyPermit.setFacilityName(environmentRequest.getFacilityName());
        appyPermit.setStatus(Status.PENDING);
        appyPermit.setPermitType(environmentRequest.getPermitType());
        appyPermit.setWasteDescription(environmentRequest.getWasteDescription());
        appyPermit.setPhone(environmentRequest.getPhone());
        appyPermit.setIndustryType(environmentRequest.getIndustryType());
        appyPermit.setWasteQuantity(environmentRequest.getWasteQuantity());
        appyPermit.setOperationalLicenseNumber(
                environmentRequest.getOperationalLicenseNumber()
        );
        appyPermit.setHasEnvironmentalAudit(true);
        appyPermit.setIsPayed(false);
        // Provisional: reset when the permit is issued (the column is NOT NULL)
        appyPermit.setExpiresAt(LocalDateTime.now().plusYears(1));
        appyPermit.setDisposalFrequency(environmentRequest.getDisposalFrequency());
        appyPermit.setDisposalMethod(environmentRequest.getDisposalMethod());
        appyPermit.setWasteSource(SourceOfWaste.HOUSEHOLD);
        appyPermit.setCreatedBy(getCurrentUser());

        // Save application
        appyPermit = environmentRepository.save(appyPermit);

        Inspection inspection = new Inspection();
        inspection.setSourceService("APPLICATION PERMIT");
        inspection.setApplicantName(appyPermit.getApplicantName());
        inspection.setApplicationType(appyPermit.getIndustryType());
        inspection.setEnvironment(appyPermit);
        ApplicationPaymentInfo payment = workflowService.open(ServiceType.BASEPA_ENV,
                appyPermit.getId(), appyPermit.getCreatedBy(), inspection, appyPermit.getEmail());

        return EnvironmentResponse.builder()
                .id(appyPermit.getId())
                .isPayed(false)
                .payment(payment)
                .email(appyPermit.getEmail())
                .address(appyPermit.getAddress())
                .applicantName(appyPermit.getApplicantName())
                .disposalMethod(appyPermit.getDisposalMethod())
                .facilityName(appyPermit.getFacilityName())
                .permitType(appyPermit.getPermitType())
                .applicationDate(appyPermit.getApplicationDate())
                .status(appyPermit.getStatus())
                .wasteQuantity(appyPermit.getWasteQuantity())
                .disposalFrequency(appyPermit.getDisposalFrequency())
                .wasteDescription(appyPermit.getWasteDescription())
                .phone(appyPermit.getPhone())
                .industryType(appyPermit.getIndustryType())
                .operationalLicenseNumber(
                        appyPermit.getOperationalLicenseNumber()
                )
                .contactPerson(appyPermit.getContactPerson())
                .facilityAddress(appyPermit.getFacilityAddress())
                .build();
    }
    @Override
    public List<EnvironmentResponse> getAll() {
        List<EnvironmentApplication> appyPermit;
        if (isAdmin()) {
            appyPermit = environmentRepository.findAllByOrderByCreatedAtDesc();
        } else {
            appyPermit = environmentRepository.findByCreatedByOrderByCreatedAtDesc(getCurrentUser());
        }
        return appyPermit.stream().map(permit -> EnvironmentResponse.builder()
                .id(permit.getId())
                .phone(permit.getPhone())
                .applicationDate(permit.getApplicationDate())
                .status(permit.getStatus())
                .facilityName(permit.getFacilityName())
                .disposalLocation(permit.getDisposalLocation())
                .facilityAddress(permit.getFacilityAddress())
                .industryType(permit.getIndustryType())
                .applicantName(permit.getApplicantName())
                .contactPerson(permit.getContactPerson())
                .address(permit.getAddress())
//                .authorizationUrl(permit.getAuthorizationUrl())
                .permitType(permit.getPermitType())
                .wasteQuantity(permit.getWasteQuantity())
                .disposalFrequency(permit.getDisposalFrequency())
                .disposalMethod(permit.getDisposalMethod())
                .disposalLocation(permit.getDisposalLocation())
                .hasEnvironmentalAudit(permit.getHasEnvironmentalAudit())
                .operationalLicenseNumber(permit.getOperationalLicenseNumber())
                .isPayed(permit.getIsPayed())
                .email(permit.getEmail()).build()
        ).collect(Collectors.toList());
    }


    @Override
    @Transactional
    public ApprovalResponse approveRequest(Long id, ApprovalRequest commentRequest) {
        return decide(id, Status.APPROVED, commentRequest.getComment());
    }

    @Override
    @Transactional
    public ApprovalResponse rejectRequest(Long id, ApprovalRequest commentRequest) {
        return decide(id, Status.REJECTED, commentRequest.getComment());
    }

    private ApprovalResponse decide(Long id, Status decision, String comment) {
        Inspection inspection = inspectionRepository.findFirstByEnvironmentIdOrderByIdDesc(id)
                .orElseThrow(() -> new ResourceNotFoundException("No inspection exists for this application"));
        workflowService.changeStatus(inspection, decision, SecurityUtils.getCurrentUserEmail(), comment);
        return ApprovalResponse.builder().id(id).comment(comment).build();
    }

    @Override
    @Transactional
    public EnvironmentResponse renewPermit(PermitRenewRequest permitRenewRequest) {
        User user = getCurrentUser();
        EnvironmentApplication renew = environmentRepository
                .findByoperationalLicenseNumber(permitRenewRequest.getOperationalLicenseNumber())
                .filter(permit -> permit.getCreatedBy() == null || permit.getCreatedBy().getId().equals(user.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Permit with this operational licence number not found"));
        if (renew.getStatus() != Status.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an approved permit can be renewed");
        }

        renew.setStatus(Status.PENDING);
        renew.setIsPayed(false);
        renew.setRenewedAt(LocalDateTime.now());
        environmentRepository.save(renew);

        // The schema allows one inspection per permit, so renewal reopens it; tracking keeps the history
        Inspection inspection = inspectionRepository
                .findFirstByEnvironmentIdOrderByIdDesc(renew.getId()).orElseGet(Inspection::new);
        inspection.setSourceService("RENEW APPLICATION PERMIT");
        inspection.setApplicantName(renew.getApplicantName());
        inspection.setApplicationType(renew.getIndustryType());
        inspection.setEnvironment(renew);
        ApplicationPaymentInfo payment = workflowService.open(ServiceType.BASEPA_ENV_RENEWAL,
                renew.getId(), user, inspection, renew.getEmail());

        EnvironmentResponse response = toResponse(renew);
        response.setPayment(payment);
        return response;
    }

    @Override
    public EnvironmentSummaryResponse getEnvironmentSummary() {
        EnvironmentSummaryResponse environment = new EnvironmentSummaryResponse();
        User user = getCurrentUser();
        boolean isAdminUser = isAdmin();

        if (isAdminUser) {
            environment.setTotalApproved((int) environmentRepository.countByStatus(Status.APPROVED));
            environment.setTotalRejected((int) environmentRepository.countByStatus(Status.REJECTED));
            environment.setTotalPending((int) environmentRepository.countByStatus(Status.PENDING));
            environment.setTotalReviewed((int) environmentRepository.countByStatus(Status.REVIEWED));
            environment.setTotalRegisteredEnvironment(Math.toIntExact(environmentRepository.count()));
        } else {
            environment.setTotalApproved((int) environmentRepository.countByStatusAndCreatedBy(Status.APPROVED, user));
            environment.setTotalRejected((int) environmentRepository.countByStatusAndCreatedBy(Status.REJECTED, user));
            environment.setTotalPending((int) environmentRepository.countByStatusAndCreatedBy(Status.PENDING, user));
            environment.setTotalReviewed((int) environmentRepository.countByStatusAndCreatedBy(Status.REVIEWED, user));
            environment.setTotalRegisteredEnvironment(Math.toIntExact(environmentRepository.countByCreatedBy(user)));
        }
        return environment;
    }

    @Override
    public Page<EnvironmentResponse> getAllAppliedPermit(int page, int size, String sortBy, String sortDir) {
        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name())
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        PageRequest pageRequest = PageRequest.of(page, size, sort);
        Page<EnvironmentApplication> permitsPage;
        if (isAdmin()) {
            permitsPage = environmentRepository.findAll(pageRequest);
        } else {
            permitsPage = environmentRepository.findByCreatedBy(getCurrentUser(), pageRequest);
        }
        return permitsPage.map(permit -> EnvironmentResponse.builder()
                        .id(permit.getId())
                        .phone(permit.getPhone())
                        .applicationDate(permit.getApplicationDate())
                        .status(permit.getStatus())
                        .facilityName(permit.getFacilityName())
                        .disposalLocation(permit.getDisposalLocation())
                        .facilityAddress(permit.getFacilityAddress())
                        .industryType(permit.getIndustryType())
                        .applicantName(permit.getApplicantName())
                        .contactPerson(permit.getContactPerson())
                        .address(permit.getAddress())
//                        .authorizationUrl(permit.getAuthorizationUrl())
                        .permitType(permit.getPermitType())
                        .wasteQuantity(permit.getWasteQuantity())
                        .disposalFrequency(permit.getDisposalFrequency())
                        .disposalMethod(permit.getDisposalMethod())
                        .disposalLocation(permit.getDisposalLocation())
                        .hasEnvironmentalAudit(permit.getHasEnvironmentalAudit())
                        .operationalLicenseNumber(permit.getOperationalLicenseNumber())
                        .isPayed(permit.getIsPayed())
                .email(permit.getEmail()).build());
    }

    @Override
    public Page<EnvironmentResponse> getPaginatedPermits(int offset, int pageSize) {
        PageRequest pageRequest = PageRequest.of(offset > 0 ? offset - 1 : 0, pageSize, Sort.by(Sort.Direction.DESC, "id"));
        if (isAdminOrSuperAdmin()) {
            return environmentRepository.findAll(pageRequest).map(this::toResponse);
        }
        return environmentRepository.findByCreatedBy(getCurrentUser(), pageRequest)
                .map(this::toResponse);
    }

    private EnvironmentResponse toResponse(EnvironmentApplication permit) {
        return EnvironmentResponse.builder()
                .id(permit.getId())
                .phone(permit.getPhone())
                .applicationDate(permit.getApplicationDate())
                .status(permit.getStatus())
                .facilityName(permit.getFacilityName())
                .disposalLocation(permit.getDisposalLocation())
                .facilityAddress(permit.getFacilityAddress())
                .industryType(permit.getIndustryType())
                .applicantName(permit.getApplicantName())
                .contactPerson(permit.getContactPerson())
                .address(permit.getAddress())
//                .authorizationUrl(permit.getAuthorizationUrl())
                .permitType(permit.getPermitType())
                .wasteQuantity(permit.getWasteQuantity())
                .disposalFrequency(permit.getDisposalFrequency())
                .disposalMethod(permit.getDisposalMethod())
                .disposalLocation(permit.getDisposalLocation())
                .hasEnvironmentalAudit(permit.getHasEnvironmentalAudit())
                .operationalLicenseNumber(permit.getOperationalLicenseNumber())
                .isPayed(permit.getIsPayed())
                .email(permit.getEmail()).build();
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext()
                .getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private boolean isAdmin() {
        User user = getCurrentUser();
        if (user.getRoles() == null) return false;
        return user.getRoles().stream()
                .anyMatch(role -> "ADMIN".equalsIgnoreCase(role.getValue()) || "SUPERADMIN".equalsIgnoreCase(role.getValue()));
    }

    private boolean isAdminOrSuperAdmin() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority -> authority.equals("ROLE_ADMIN") || authority.equals("ROLE_SUPERADMIN"));
    }

    @Override
    public String getPermitUrl(Long id) {
        EnvironmentApplication permit = environmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Permit not found for the given ID"));

        if (permit.getStatus() != Status.APPROVED) {
            throw new ResourceNotFoundException("Permit is not available because the application status is " + permit.getStatus());
        }

        if (permit.getPermitUrl() == null) {
            throw new ResourceNotFoundException("Permit PDF has not been generated yet");
        }
        log.info("Permit URL for ID {}: {}", id, permit.getPermitUrl());
        return permit.getPermitUrl();
    }
}
