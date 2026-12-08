package com.automation.core.commerce.service.serviceImpl;

import com.automation.core.commerce.dto.request.ApprovalandRejectRequest;
import com.automation.core.commerce.dto.request.BusinessRegistrationRequest;
import com.automation.core.commerce.dto.request.BusinessRenewalRequest;
import com.automation.core.commerce.dto.response.ApprovalandRejectResponse;
import com.automation.core.commerce.dto.response.BusinessRegistrationResponse;
import com.automation.core.commerce.dto.response.BusinessRenewalResponse;
import com.automation.core.commerce.dto.response.BusinessSummaryResponse;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.model.BusinessType;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.commerce.repository.BusinessTypeRepository;
import com.automation.core.commerce.service.service.BusinessRegistrationService;
import com.automation.core.global.exception.CustomException;
import com.automation.core.global.exception.GlobalException;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.service.ApplicationTrackingService;
import com.automation.core.inspection.dto.request.InspectionRequest;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.InspectionService.InspectionService;
import com.automation.core.payment.dto.request.PaymentRequest;
import com.automation.core.payment.service.PaymentService;
import com.automation.util.enums.Status;
import com.automation.util.PermitUtil;
import com.automation.util.FileStorageUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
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
import java.util.UUID;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class BusinessRegistrationServiceImpl implements BusinessRegistrationService {
    private final BusinessRepository businessRepository;
    private final BusinessTypeRepository businessTypeRepository;
    private final PaymentService paymentService;
    private final InspectionRepository inspectionRepository;
    private final UserRepository userRepository;
    private final FileStorageUtil fileStorageUtil;
    private final ApplicationTrackingService trackingService;
    private final ApplicationNotificationService applicationNotificationService;


    @Override
    public BusinessRegistrationResponse register(
            BusinessRegistrationRequest businessRegistrationRequest) {

        // Validate business number
        if (businessRegistrationRequest.getBusinessNumber() == null ||
                businessRegistrationRequest.getBusinessNumber().isEmpty()) {

            throw new CustomException("Business number is required");
        }

        if (businessRegistrationRequest.getBusinessNumber().length() < 5) {
            throw new CustomException(
                    "Business number must be at least 5 characters long"
            );
        }

        // Check if business already exists
        BusinessRegistration businessRegistration =
                businessRepository.findBybusinessNumber(
                        businessRegistrationRequest.getBusinessNumber()
                );

        if (businessRegistration != null) {
            throw new GlobalException("Business already exists");
        }

        // Build payment request
        PaymentRequest paymentRequest = PaymentRequest.builder()
                .amount(15000)
                .bearer(1)
                .callbackUrl("https://bauchi-mda.netlify.app/")
                .channels(List.of("card", "bank"))
                .customerFirstName(businessRegistrationRequest.getOwnerName())
                .customerLastName(businessRegistrationRequest.getOwnerName())
                .customerPhoneNumber(businessRegistrationRequest.getPhone())
                .email(businessRegistrationRequest.getEmail())
                .build();

        // Call payment gateway
        // ResponseEntity<String> paymentResponse =
        //         paymentService.initializePayment(paymentRequest);

        // Create business registration
        businessRegistration = new BusinessRegistration();

        businessRegistration.setBusinessNumber(
                businessRegistrationRequest.getBusinessNumber()
        );

        businessRegistration.setBusinessName(
                businessRegistrationRequest.getBusinessName()
        );

        businessRegistration.setEmail(
                businessRegistrationRequest.getEmail()
        );

        businessRegistration.setPhone(
                businessRegistrationRequest.getPhone()
        );

        businessRegistration.setAddress(
                businessRegistrationRequest.getAddress()
        );

        businessRegistration.setStatus(Status.PENDING);
        businessRegistration.setComment(businessRegistrationRequest.getComment());
        businessRegistration.setOwnerName( businessRegistrationRequest.getOwnerName() );
        businessRegistration.setDateRegistered(LocalDate.now());
        businessRegistration.setIsPayed(false);
        businessRegistration.setCreatedBy(getCurrentUser());

        // Save business registration
        businessRegistration = businessRepository.save(businessRegistration);

        // Register in centralized tracking
        trackingService.registerApplication(
                "COMMERCE_BUSINESS",
                businessRegistration.getId(),
                businessRegistration.getCreatedBy()
        );

        // Create inspection record
        Inspection inspection = new Inspection();

        inspection.setRequestId(UUID.randomUUID());
        inspection.setSourceService("BUSINESS REGISTRATION");

        inspection.setApplicantName(
                businessRegistrationRequest.getOwnerName()
        );

        inspection.setApplicationType(
                businessRegistrationRequest.getBusinessName()
        );

        inspection.setBusinessRegistration(businessRegistration);
        inspection.setStatus(Status.PENDING);
        inspection.setCreatedAt(LocalDateTime.now());

        inspectionRepository.save(inspection);

        // Send successful application notification
        applicationNotificationService.sendApplicationSubmittedEmail(
                businessRegistration.getEmail(),
                businessRegistration.getOwnerName(),
                "Business Registration",
                String.valueOf(businessRegistration.getId()),
                businessRegistration.getDateRegistered(),
                businessRegistration.getStatus().name()
        );

        // Return response
        return BusinessRegistrationResponse.builder()
                .id(businessRegistration.getId())
                .comment(businessRegistration.getComment())
                .status(businessRegistration.getStatus())
                .businessName(businessRegistration.getBusinessName())
                .businessNumber(businessRegistration.getBusinessNumber())
                .dateRegistered(businessRegistration.getDateRegistered())
                .ownerName(businessRegistration.getOwnerName())
                .phone(businessRegistration.getPhone())
                .address(businessRegistration.getAddress())
                .email(businessRegistration.getEmail())
                .authorizationUrl(businessRegistration.getAuthorizationUrl())
                .isRenewal(true)
                .isPayed(false)
                .build();
    }


//    @Override
//    public BusinessRegistrationResponse register(BusinessRegistrationRequest businessRegistrationRequest) {
//        BusinessRegistration businessRegistration = businessRepository.findBybusinessNumber(businessRegistrationRequest.getBusinessNumber());
//
//        // Validate business Number
//        if (businessRegistrationRequest.getBusinessNumber() == null || businessRegistrationRequest.getBusinessNumber().isEmpty()) {
//            throw new CustomException("Business number is required");
//        }
//        if (businessRegistrationRequest.getBusinessNumber().length() < 5) {
//            throw new CustomException("Business number must be at least 5 characters long");
//        }
//
//        // Build payment request
//        PaymentRequest paymentRequest = PaymentRequest.builder()
//                .amount(15000)
//                .bearer(1)
//                .callbackUrl("https://bauchi-mda.netlify.app/")
//                .channels(List.of("card", "bank"))
//                .customerFirstName(businessRegistrationRequest.getOwnerName())
//                .customerLastName(businessRegistrationRequest.getOwnerName())
//                .customerPhoneNumber(businessRegistrationRequest.getPhone())
//                .email(businessRegistrationRequest.getEmail())
//                .build();
//
//        // Call the payment gateway
//       // ResponseEntity<String> paymentResponse = paymentService.initializePayment(paymentRequest);
////        if (paymentResponse.getStatusCode() != HttpStatus.OK) {
////            throw new GlobalException("Unable to initiate payment");
////        }
//
//        // Parse the response JSON
//        //            ObjectMapper mapper = new ObjectMapper();
////            JsonNode root = mapper.readTree(paymentResponse.getBody());
////            int status = root.path("status").asInt();
////            if (status != 200) {
////                throw new GlobalException("Payment failed to initialize");
////            }
////            String authorizationUrl = root.path("data").path("authorizationUrl").asText();
//
//        if (businessRegistration == null) {
//        businessRegistration = new BusinessRegistration();
//        businessRegistration.setBusinessNumber(businessRegistrationRequest.getBusinessNumber());
//        businessRegistration.setBusinessName(businessRegistrationRequest.getBusinessName());
//        businessRegistration.setEmail(businessRegistrationRequest.getEmail());
//        businessRegistration.setPhone(businessRegistrationRequest.getPhone());
//        businessRegistration.setAddress(businessRegistrationRequest.getAddress());
//        businessRegistration.setStatus(Status.PENDING);
//        businessRegistration.setComment(businessRegistrationRequest.getComment());
//        businessRegistration.setOwnerName(businessRegistrationRequest.getOwnerName());
//        businessRegistration.setDateRegistered(LocalDate.now());
//      //  businessRegistration.setAuthorizationUrl(authorizationUrl);
//        businessRegistration.setIsPayed(false);
//        businessRegistration.setCreatedBy(getCurrentUser());
//            // businessRegistration.setBusinessType(businessType);
//         businessRepository.save(businessRegistration);
//
//         // Register in centralized tracking
//         trackingService.registerApplication("COMMERCE_BUSINESS", businessRegistration.getId(), businessRegistration.getCreatedBy());
//
//
//            Inspection inspection = new Inspection();
//            inspection.setRequestId(UUID.randomUUID());
//            inspection.setSourceService("BUSINESS REGISTRATION");
//            inspection.setApplicantName(businessRegistrationRequest.getOwnerName());
//            inspection.setApplicationType(businessRegistrationRequest.getBusinessName());
//            inspection.setBusinessRegistration(businessRegistration);
//            inspection.setStatus(Status.PENDING);
//            inspection.setCreatedAt(LocalDateTime.now());
//            inspectionRepository.save(inspection);
//
//
//    }else {
//        throw new GlobalException("Business already exists");
//    }
//
//
//        return BusinessRegistrationResponse.builder()
//                .id(businessRegistration.getId())
//                .comment(businessRegistrationRequest.getComment())
//                .status(businessRegistrationRequest.getStatus())
//                .businessName(businessRegistrationRequest.getBusinessName())
//                .businessNumber(businessRegistrationRequest.getBusinessNumber())
//                .dateRegistered(LocalDate.now())
//                .ownerName(businessRegistrationRequest.getOwnerName())
//                .phone(businessRegistrationRequest.getPhone())
//                .address(businessRegistrationRequest.getAddress())
//                .email(businessRegistrationRequest.getEmail())
//                .authorizationUrl(businessRegistration.getAuthorizationUrl())
//              //  .authorizationUrl(authorizationUrl)
//                .isRenewal(true)
//                .isPayed(false)
//                .build();
//    }

    @Override
    public List<BusinessRegistrationResponse> getRegisteredBusiness() {
        List<BusinessRegistration> businessRegistrations;
        if (com.automation.util.SecurityUtils.isAdminOrSuperAdmin()) {
            businessRegistrations = businessRepository.findAll();
        } else {
            businessRegistrations = businessRepository.findByCreatedByOrderByCreatedAtDesc(getCurrentUser());
        }
        return businessRegistrations.stream().map(businessRegistration -> BusinessRegistrationResponse.builder()
                .id(businessRegistration.getId())
                .email(businessRegistration.getEmail())
                .ownerName(businessRegistration.getOwnerName())
                .businessName(businessRegistration.getBusinessName())
                .address(businessRegistration.getAddress())
                .businessNumber(businessRegistration.getBusinessNumber())
                .isRenewal(true)
                .comment(businessRegistration.getComment())
                .status(businessRegistration.getStatus())
                .phone(businessRegistration.getPhone())
                .authorizationUrl(businessRegistration.getAuthorizationUrl())
                .dateRegistered(businessRegistration.getDateRegistered()).build()
        ).collect(Collectors.toList());
    }

    @Override
    public BusinessRegistrationResponse verifyBusiness(String businessNumber) {
        BusinessRegistration businessRegistration = businessRepository.findBybusinessNumber(businessNumber);
        if (businessRegistration == null) {
            throw new CustomException("Invalid business number");
        }
        return BusinessRegistrationResponse.builder()
                .id(businessRegistration.getId())
                .businessName(businessRegistration.getBusinessName())
                .businessNumber(businessRegistration.getBusinessNumber())
                .address(businessRegistration.getAddress())
                .email(businessRegistration.getEmail())
                .phone(businessRegistration.getPhone())
                .comment(businessRegistration.getComment())
                .ownerName(businessRegistration.getOwnerName())
                .dateRegistered(businessRegistration.getDateRegistered())
                .isRenewal(businessRegistration.isRenewal())
                .build();
    }

    @Override
    public BusinessRenewalResponse renewBusiness(BusinessRenewalRequest businessRenewalRequest) {
        BusinessRegistration registration = businessRepository.findBybusinessNumber(businessRenewalRequest.getBusinessNumber());

        if (registration.getBusinessNumber() == null || registration.getBusinessNumber().isEmpty()) {
            throw new GlobalException("Business not found or not yet due for renewal.");
        }

        //payment request
        PaymentRequest paymentRequest = PaymentRequest.builder()
                .amount(250000)
                .bearer(1)
                .callbackUrl("https://bauchi-mda.netlify.app/")
                .channels(List.of("card", "bank"))
                .customerFirstName(registration.getOwnerName())
                .customerLastName(registration.getOwnerName())
                .customerPhoneNumber(registration.getPhone())
                .email(registration.getEmail())
                .build();

        ResponseEntity<String> paymentResponse = paymentService.initializePayment(paymentRequest);
        if (paymentResponse.getStatusCode() != HttpStatus.OK) {
            throw new GlobalException("Unable to initiate payment");
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(paymentResponse.getBody());
            int status = root.path("status").asInt();
            if (status != 200) {
                throw new GlobalException("Payment failed to initialize");
            }

            String authorizationUrl = root.path("data").path("authorizationUrl").asText();

        registration.setStatus(Status.PENDING);
        businessRepository.save(registration);

        // Update in centralized tracking
        trackingService.updateStatus(
            "COMMERCE_BUSINESS_" + registration.getId(),
            ApplicationStatus.PENDING,
            "RENEWAL_SUBMITTED",
            "System",
            "Business renewal application submitted"
        );

            Inspection inspection = new Inspection();
            inspection.setRequestId(UUID.randomUUID());
            inspection.setSourceService("RENEW BUSINESS REGISTRATION");
            inspection.setApplicantName(registration.getOwnerName());
            inspection.setApplicationType(registration.getBusinessName());
            inspection.setBusinessRegistration(registration);
            inspection.setStatus(Status.PENDING);
            inspection.setCreatedAt(LocalDateTime.now());
            inspectionRepository.save(inspection);

        return BusinessRenewalResponse.builder()
                .id(registration.getId())
                .businessNumber(registration.getBusinessNumber())
                .renewalDate(registration.getRenewalDate())
                .status(registration.getStatus())
                .authorizationUrl(authorizationUrl)
                .businessName(registration.getBusinessName()).build();
        } catch (IOException e) {
            throw new GlobalException("Payment gateway response parsing error");
        }
    }

    @Override
    public ApprovalandRejectResponse approveRequest(String businessNumber, ApprovalandRejectRequest comment) {
        BusinessRegistration registration = businessRepository.findBybusinessNumber(businessNumber);
        if (registration == null) {
            throw new GlobalException("Business not found or not yet due for renewal.");
        }
        registration.setStatus(Status.APPROVED);
        registration.setComment(comment.getComment());
        registration.setRenewalDate(LocalDate.now());

        // Update in centralized tracking
        trackingService.updateStatus(
            "COMMERCE_BUSINESS_" + registration.getId(),
            ApplicationStatus.APPROVED,
            "FINAL_APPROVAL",
            "Officer",
            comment.getComment()
        );

        try {
            byte[] permitPdf = PermitUtil.generateBusinessPremisesPermit(registration);
            String filename = "permit_" + registration.getBusinessNumber() + "_" + System.currentTimeMillis() + ".pdf";
            String permitUrl = fileStorageUtil.store(permitPdf, filename);
            registration.setPermitUrl(permitUrl);
            registration.setPermitGeneratedDate(LocalDateTime.now());
        } catch (IOException e) {
            throw new GlobalException("Failed to generate and store business permit");
        }

        businessRepository.save(registration);
        return ApprovalandRejectResponse.builder()
                .id(registration.getId())
                .comment(registration.getComment())
                .build();
    }


    @Override
    public ApprovalandRejectResponse rejectRequest(String businessNumber, ApprovalandRejectRequest request) {
        BusinessRegistration registration = businessRepository.findBybusinessNumber(businessNumber);
        if (registration == null) {
            throw new GlobalException("Business not found or not yet due for renewal.");
        }

        registration.setStatus(Status.REJECTED);
        registration.setComment(request.getComment());

        // Update in centralized tracking
        trackingService.updateStatus(
            "COMMERCE_BUSINESS_" + registration.getId(),
            ApplicationStatus.REJECTED,
            "REJECTION",
            "Officer",
            request.getComment()
        );

        businessRepository.save(registration);

        return ApprovalandRejectResponse.builder()
                .id(registration.getId())
                .comment(registration.getComment())
                .build();
    }

    @Override
    public BusinessSummaryResponse getBusinessSummary() {
        User user = getCurrentUser();
        BusinessSummaryResponse businessRegistrationResponse = new BusinessSummaryResponse();
        businessRegistrationResponse.setTotalApproved((int) businessRepository.countByStatusAndCreatedBy(Status.APPROVED, user));
        businessRegistrationResponse.setTotalRejected((int) businessRepository.countByStatusAndCreatedBy(Status.REJECTED, user));
        businessRegistrationResponse.setTotalPending((int) businessRepository.countByStatusAndCreatedBy(Status.PENDING, user));
        businessRegistrationResponse.setTotalReviewed((int) businessRepository.countByStatusAndCreatedBy(Status.REVIEWED, user));

        long totalRegistered = businessRepository.findByCreatedByOrderByCreatedAtDesc(user).size();
        businessRegistrationResponse.setTotalRegisteredBusiness(Math.toIntExact(totalRegistered));

        return businessRegistrationResponse;

    }

    @Override
    public Page<BusinessRegistrationResponse> getAllRegisteredBusiness(int page, int size, String sortBy, String sortDir) {
        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name())
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();

        PageRequest pageRequest = PageRequest.of(page, size, sort);

        if (com.automation.util.SecurityUtils.isAdminOrSuperAdmin()) {
            return businessRepository.findAll(pageRequest).map(this::toResponse);
        }

        return businessRepository.findByCreatedBy(getCurrentUser(), pageRequest)
                .map(this::toResponse);
    }

    @Override
    public Page<BusinessRegistrationResponse> getPaginatedBusinesses(int offset, int pageSize) {
        PageRequest pageRequest = PageRequest.of(offset > 0 ? offset - 1 : 0, pageSize, Sort.by(Sort.Direction.DESC, "id"));
        if (com.automation.util.SecurityUtils.isAdminOrSuperAdmin()) {
            return businessRepository.findAll(pageRequest).map(this::toResponse);
        }

        return businessRepository.findByCreatedBy(getCurrentUser(), pageRequest)
                .map(this::toResponse);
    }

    private BusinessRegistrationResponse toResponse(BusinessRegistration businessRegistration) {
        return BusinessRegistrationResponse.builder()
                .id(businessRegistration.getId())
                .businessName(businessRegistration.getBusinessName())
                .businessNumber(businessRegistration.getBusinessNumber())
                .address(businessRegistration.getAddress())
                .email(businessRegistration.getEmail())
                .phone(businessRegistration.getPhone())
                .comment(businessRegistration.getComment())
                .ownerName(businessRegistration.getOwnerName())
                .dateRegistered(businessRegistration.getDateRegistered())
                .status(businessRegistration.getStatus())
                .authorizationUrl(businessRegistration.getAuthorizationUrl())
                .isRenewal(businessRegistration.isRenewal())
                .build();
    }

    private boolean isAdminOrSuperAdmin() {
        return com.automation.util.SecurityUtils.isAdminOrSuperAdmin();
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext()
                .getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Override
    public String getPermitUrl(String businessNumber) {
        BusinessRegistration registration = businessRepository.findBybusinessNumber(businessNumber);
        if (registration == null || registration.getPermitUrl() == null) {
            throw new ResourceNotFoundException("Permit not found for the given business number");
        }
        return registration.getPermitUrl();
    }
}

