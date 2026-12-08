package com.automation.core.basepa.service.EnvironmentServiceImpl;

import com.automation.core.basepa.dto.request.ApprovalRequest;
import com.automation.core.basepa.dto.request.EnvironmentRequest;
import com.automation.core.basepa.dto.request.PermitRenewRequest;
import com.automation.core.basepa.dto.response.ApprovalResponse;
import com.automation.core.basepa.dto.response.EnvironmentResponse;
import com.automation.core.basepa.dto.response.EnvironmentSummaryResponse;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.service.ApplicationTrackingService;
import com.automation.util.PermitUtil;
import com.automation.util.FileStorageUtil;
import com.automation.core.basepa.service.EnvironmentService.EnvironmentService;
import com.automation.core.commerce.dto.request.ApprovalandRejectRequest;
import com.automation.core.commerce.dto.request.BusinessRenewalRequest;
import com.automation.core.commerce.dto.response.ApprovalandRejectResponse;
import com.automation.core.commerce.dto.response.BusinessRegistrationResponse;
import com.automation.core.commerce.dto.response.BusinessRenewalResponse;
import com.automation.core.commerce.dto.response.BusinessSummaryResponse;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.global.exception.CustomException;
import com.automation.core.global.exception.GlobalException;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.dto.request.InspectionRequest;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.InspectionService.InspectionService;
import com.automation.core.payment.dto.request.PaymentRequest;
import com.automation.core.payment.service.PaymentService;
import com.automation.util.enums.PermitType;
import com.automation.util.enums.SourceOfWaste;
import com.automation.util.enums.Status;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
@Slf4j
public class EnvironmentServiceImpl implements EnvironmentService {
    private final EnvironmentRepository environmentRepository;
    private final PaymentService paymentService;
    private final InspectionRepository inspectionRepository;
    private final UserRepository userRepository;
    private final FileStorageUtil fileStorageUtil;
    private final ApplicationTrackingService trackingService;
    private final ApplicationNotificationService applicationNotificationService;

    @Override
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
        appyPermit.setIsPayed(true);
        appyPermit.setDisposalFrequency(environmentRequest.getDisposalFrequency());
        appyPermit.setDisposalMethod(environmentRequest.getDisposalMethod());
        appyPermit.setWasteSource(SourceOfWaste.HOUSEHOLD);
        appyPermit.setCreatedBy(getCurrentUser());

        // Save application
        appyPermit = environmentRepository.save(appyPermit);

        // Register application in centralized tracking
        trackingService.registerApplication(
                "BASEPA_ENV",
                appyPermit.getId(),
                appyPermit.getCreatedBy()
        );

        // Create inspection record
        Inspection inspection = new Inspection();

        inspection.setRequestId(UUID.randomUUID());
        inspection.setSourceService("APPLICATION PERMIT");
        inspection.setStatus(Status.PENDING);
        inspection.setCreatedAt(LocalDateTime.now());
        inspection.setApplicantName(environmentRequest.getApplicantName());
        inspection.setApplicationType(environmentRequest.getIndustryType());
        inspection.setEnvironment(appyPermit);

        inspectionRepository.save(inspection);

        // Send successful application notification
        applicationNotificationService.sendApplicationSubmittedEmail(
                appyPermit.getEmail(),
                appyPermit.getApplicantName(),
                "Environmental Permit",
                String.valueOf(appyPermit.getId()),
                appyPermit.getApplicationDate(),
                appyPermit.getStatus().name()
        );

        return EnvironmentResponse.builder()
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
//    @Override
//    public EnvironmentResponse apply(EnvironmentRequest environmentRequest) {
//        EnvironmentApplication appyPermit = environmentRepository.findByemail(environmentRequest.getEmail());
//
//        // Step 2: Build payment request
////        PaymentRequest paymentRequest = PaymentRequest.builder()
////                .amount(15000)
////                .bearer(1)
////                .callbackUrl("https://bauchi-mda.netlify.app/")
////                .channels(List.of("card", "bank"))
////                .customerFirstName(environmentRequest.getApplicantName())
////                .customerLastName(environmentRequest.getApplicantName())
////                .customerPhoneNumber(environmentRequest.getPhone())
////                .email(environmentRequest.getEmail())
////                .build();
//
//        // Step 3: Call the payment gateway
////        ResponseEntity<String> paymentResponse = paymentService.initializePayment(paymentRequest);
////        if (paymentResponse.getStatusCode() != HttpStatus.OK) {
////            throw new GlobalException("Unable to initiate payment");
////        }
//
//        // Step 4: Parse the response JSON
//        //            ObjectMapper mapper = new ObjectMapper();
////            JsonNode root = mapper.readTree(paymentResponse.getBody());
////            int status = root.path("status").asInt();
////            if (status != 200) {
////                throw new GlobalException("Payment failed to initialize");
////            }
////            String authorizationUrl = root.path("data").path("authorizationUrl").asText();
////            log.info("Authorization URL: {}", authorizationUrl);
//
//        if (appyPermit == null) {
//            appyPermit = new EnvironmentApplication();
//            appyPermit.setEmail(environmentRequest.getEmail());
//            appyPermit.setAddress(environmentRequest.getAddress());
//            appyPermit.setApplicationDate(LocalDate.now());
//            appyPermit.setContactPerson(environmentRequest.getContactPerson());
//            appyPermit.setApplicantName(environmentRequest.getApplicantName());
//            appyPermit.setFacilityAddress(environmentRequest.getFacilityAddress());
//            appyPermit.setFacilityName(environmentRequest.getFacilityName());
//            appyPermit.setStatus(Status.PENDING);
//            appyPermit.setPermitType(environmentRequest.getPermitType());
//            appyPermit.setWasteDescription(environmentRequest.getWasteDescription());
//            appyPermit.setPhone(environmentRequest.getPhone());
////            appyPermit.setAuthorizationUrl(authorizationUrl);
//            appyPermit.setIndustryType(environmentRequest.getIndustryType());
//            appyPermit.setWasteQuantity(environmentRequest.getWasteQuantity());
//            appyPermit.setOperationalLicenseNumber(environmentRequest.getOperationalLicenseNumber());
//            appyPermit.setHasEnvironmentalAudit(true);
//            appyPermit.setIsPayed(true);
//            appyPermit.setDisposalFrequency(environmentRequest.getDisposalFrequency());
//            appyPermit.setDisposalMethod(environmentRequest.getDisposalMethod());
//
//            appyPermit.setWasteSource(SourceOfWaste.HOUSEHOLD);
//            appyPermit.setCreatedBy(getCurrentUser());
//            environmentRepository.save(appyPermit);
//
//            // Register in centralized tracking
//            trackingService.registerApplication("BASEPA_ENV", appyPermit.getId(), appyPermit.getCreatedBy());
//
//
//            Inspection inspection = new Inspection();
//            inspection.setRequestId(UUID.randomUUID());
//            inspection.setSourceService("APPLICATION PERMIT");
//            inspection.setStatus(Status.PENDING);
//            inspection.setCreatedAt(LocalDateTime.now());
//            inspection.setApplicantName(environmentRequest.getApplicantName());
//            inspection.setApplicationType(environmentRequest.getIndustryType());
//            inspection.setEnvironment(appyPermit);
//            inspectionRepository.save(inspection);
//
//        }
//        else {
//            throw new ResourceNotFoundException("Resource Not Found");
//        }
//
//        return EnvironmentResponse.builder()
//                .email(environmentRequest.getEmail())
//                .address(environmentRequest.getAddress())
//                .applicantName(environmentRequest.getApplicantName())
//                .disposalLocation(environmentRequest.getDisposalLocation())
//                .disposalMethod(environmentRequest.getDisposalMethod())
//                .facilityName(environmentRequest.getFacilityName())
//                .permitType(environmentRequest.getPermitType())
//                .wasteSource(environmentRequest.getWasteSource())
//                .applicationDate(environmentRequest.getApplicationDate())
//                .status(environmentRequest.getStatus())
//                .wasteQuantity(environmentRequest.getWasteQuantity())
//                .disposalFrequency(environmentRequest.getDisposalFrequency())
//                .wasteDescription(environmentRequest.getWasteDescription())
//                .phone(environmentRequest.getPhone())
//                .industryType(environmentRequest.getIndustryType())
//                .operationalLicenseNumber(environmentRequest.getOperationalLicenseNumber())
//                .contactPerson(environmentRequest.getContactPerson())
//                .facilityAddress(environmentRequest.getFacilityAddress())
////                .authorizationUrl(authorizationUrl)
//                .hasEnvironmentalAudit(environmentRequest.getHasEnvironmentalAudit())
//                .build();
//    }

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
                .email(permit.getEmail()).build()
        ).collect(Collectors.toList());
    }


    @Override
    public ApprovalResponse approveRequest(Long id, ApprovalRequest commentRequest) {
        EnvironmentApplication permit = environmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource Not Found"));
        permit.setStatus(Status.APPROVED);
        permit.setComment(commentRequest.getComment());
        permit.setApprovalDate(LocalDate.now());

        // Update in centralized tracking
        trackingService.updateStatus(
            "BASEPA_ENV_" + permit.getId(),
            ApplicationStatus.APPROVED,
            "FINAL_APPROVAL",
            "Officer",
            commentRequest.getComment()
        );

        try {
            byte[] permitPdf = PermitUtil.generateEnvironmentPermit(permit);
            String filename = "env_permit_" + permit.getId() + "_" + System.currentTimeMillis() + ".pdf";
            String permitUrl = fileStorageUtil.store(permitPdf, filename);
            permit.setPermitUrl(permitUrl);
            permit.setPermitGeneratedDate(LocalDateTime.now());
        } catch (IOException e) {
            throw new GlobalException("Failed to generate and store environmental permit");
        }

        environmentRepository.save(permit);
        return ApprovalResponse.builder()
                .comment(permit.getComment())
                .build();
    }


    @Override
    public ApprovalResponse rejectRequest(Long id, ApprovalRequest commentRequest) {
        EnvironmentApplication rejectPermit = environmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resource Not Found"));

        rejectPermit.setStatus(Status.REJECTED);
        rejectPermit.setComment(commentRequest.getComment());
        rejectPermit.setRejectionDate(LocalDate.now());

        // Update in centralized tracking
        trackingService.updateStatus(
            "BASEPA_ENV_" + rejectPermit.getId(),
            ApplicationStatus.REJECTED,
            "REJECTION",
            "Officer",
            commentRequest.getComment()
        );
        environmentRepository.save(rejectPermit);

        return ApprovalResponse.builder()
                .comment(rejectPermit.getComment())
                .id(rejectPermit.getId())
                .build();
    }



    @Override
    public EnvironmentResponse renewPermit(PermitRenewRequest permitRenewRequest) {
        EnvironmentApplication renew = environmentRepository.findByoperationalLicenseNumber(permitRenewRequest.getOperationalLicenseNumber()).orElseThrow(()-> new GlobalException("Permit with Operational Id not found"));
        renew.setStatus(Status.PENDING);

        if (renew.getOperationalLicenseNumber() == null || renew.getOperationalLicenseNumber().isEmpty()) {
            throw new CustomException("Operational License Number is required for renewal");
        }

        PaymentRequest paymentRequest = PaymentRequest.builder()
                .amount(15000)
                .bearer(1)
                .callbackUrl("https://example.com/")
                .channels(List.of("card", "bank"))
                .customerFirstName("jerry")
                .customerLastName("imo")
                .customerPhoneNumber(permitRenewRequest.getOperationalLicenseNumber())
                .email(permitRenewRequest.getEmail())
                .build();

        // Step 3: Call the payment gateway
        ResponseEntity<String> paymentResponse = paymentService.initializePayment(paymentRequest);
        if (paymentResponse.getStatusCode() != HttpStatus.OK) {
            throw new GlobalException("Unable to initiate payment");
        }

        // Step 4: Parse the response JSON
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(paymentResponse.getBody());
            int status = root.path("status").asInt();
            if (status != 200) {
                throw new GlobalException("Payment failed to initialize");
            }

//            String authorizationUrl = root.path("data").path("authorizationUrl").asText();

        environmentRepository.save(renew);

            Inspection inspection = new Inspection();
            inspection.setRequestId(UUID.randomUUID());
            inspection.setSourceService("RENEW APPLICATION PERMIT");
            inspection.setStatus(Status.PENDING);
            inspection.setCreatedAt(LocalDateTime.now());
            inspection.setApplicantName(renew.getApplicantName());
            inspection.setApplicationType(renew.getIndustryType());
            inspectionRepository.save(inspection);


        return EnvironmentResponse.builder()
                .id(renew.getId())
                .disposalLocation(renew.getDisposalLocation())
                .disposalMethod(renew.getDisposalMethod())
                .status(renew.getStatus())
                .applicantName(renew.getApplicantName())
                .email(renew.getEmail())
                .industryType(renew.getIndustryType())
                .facilityName(renew.getFacilityName())
                .phone(renew.getPhone())
//                .authorizationUrl(authorizationUrl)
                .permitType(renew.getPermitType())
                .operationalLicenseNumber(renew.getOperationalLicenseNumber()).build();
        } catch (IOException e) {
            throw new GlobalException("Payment gateway response parsing error");
        }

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
                .email(permit.getEmail()).build();
    }

//    @Override
//    public Page<EnvironmentResponse> getPaginatedPermits(int offset, int pageSize) {
//        PageRequest pageRequest = PageRequest.of(offset, pageSize);
//        Page<EnvironmentApplication> permitsPage;
//        if (isAdmin()) {
//            permitsPage = environmentRepository.findAll(pageRequest);
//        } else {
//            permitsPage = environmentRepository.findByCreatedBy(getCurrentUser(), pageRequest);
//        }
//        return permitsPage.map(permit -> EnvironmentResponse.builder()
//                        .id(permit.getId())
//                        .phone(permit.getPhone())
//                        .applicationDate(permit.getApplicationDate())
//                        .status(permit.getStatus())
//                        .facilityName(permit.getFacilityName())
//                        .disposalLocation(permit.getDisposalLocation())
//                        .facilityAddress(permit.getFacilityAddress())
//                        .industryType(permit.getIndustryType())
//                        .applicantName(permit.getApplicantName())
//                        .contactPerson(permit.getContactPerson())
//                        .address(permit.getAddress())
//                        .authorizationUrl(permit.getAuthorizationUrl())
//                        .permitType(permit.getPermitType())
//                        .wasteQuantity(permit.getWasteQuantity())
//                        .disposalFrequency(permit.getDisposalFrequency())
//                        .disposalMethod(permit.getDisposalMethod())
//                        .disposalLocation(permit.getDisposalLocation())
//                        .hasEnvironmentalAudit(permit.getHasEnvironmentalAudit())
//                        .operationalLicenseNumber(permit.getOperationalLicenseNumber())
//                        .email(permit.getEmail()).build());
//
//    }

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
