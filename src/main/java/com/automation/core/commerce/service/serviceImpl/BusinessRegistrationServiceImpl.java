package com.automation.core.commerce.service.serviceImpl;

import org.springframework.transaction.annotation.Transactional;
import com.automation.util.SecurityUtils;
import com.automation.core.global.exception.ApiException;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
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
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class BusinessRegistrationServiceImpl implements BusinessRegistrationService {
    private final BusinessRepository businessRepository;
    private final BusinessTypeRepository businessTypeRepository;
    private final InspectionRepository inspectionRepository;
    private final UserRepository userRepository;
    private final ApplicationWorkflowService workflowService;


    @Override
    @Transactional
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
        // Provisional: reset when the permit is issued (the column is NOT NULL)
        businessRegistration.setExpiresAt(LocalDateTime.now().plusYears(1));
        businessRegistration.setCreatedBy(getCurrentUser());

        // Save business registration
        businessRegistration = businessRepository.save(businessRegistration);

        Inspection inspection = new Inspection();
        inspection.setSourceService("BUSINESS REGISTRATION");
        inspection.setApplicantName(businessRegistration.getOwnerName());
        inspection.setApplicationType(businessRegistration.getBusinessName());
        inspection.setBusinessRegistration(businessRegistration);
        ApplicationPaymentInfo payment = workflowService.open(ServiceType.COMMERCE_BUSINESS,
                businessRegistration.getId(), businessRegistration.getCreatedBy(), inspection, businessRegistration.getEmail());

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
                .isRenewal(false)
                .isPayed(false)
                .payment(payment)
                .build();
    }


    @Override
    public List<BusinessRegistrationResponse> getRegisteredBusiness() {
        List<BusinessRegistration> businessRegistrations;
        if (com.automation.util.SecurityUtils.canViewAllApplications()) {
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
                .isPayed(businessRegistration.getIsPayed())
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
    @Transactional
    public BusinessRenewalResponse renewBusiness(BusinessRenewalRequest businessRenewalRequest) {
        User user = getCurrentUser();
        BusinessRegistration registration = businessRepository.findBybusinessNumber(businessRenewalRequest.getBusinessNumber());
        if (registration == null || (registration.getCreatedBy() != null && !registration.getCreatedBy().getId().equals(user.getId()))) {
            throw new ResourceNotFoundException("Business not found");
        }
        if (registration.getStatus() != Status.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an approved business can be renewed");
        }

        registration.setStatus(Status.PENDING);
        registration.setRenewal(true);
        registration.setIsPayed(false);
        businessRepository.save(registration);

        // The schema allows one inspection per business, so renewal reopens it; tracking keeps the history
        Inspection inspection = inspectionRepository
                .findFirstByBusinessRegistrationIdOrderByIdDesc(registration.getId()).orElseGet(Inspection::new);
        inspection.setSourceService("RENEW BUSINESS REGISTRATION");
        inspection.setApplicantName(registration.getOwnerName());
        inspection.setApplicationType(registration.getBusinessName());
        inspection.setBusinessRegistration(registration);
        ApplicationPaymentInfo payment = workflowService.open(ServiceType.COMMERCE_BUSINESS_RENEWAL,
                registration.getId(), user, inspection, registration.getEmail());

        return BusinessRenewalResponse.builder()
                .id(registration.getId())
                .businessNumber(registration.getBusinessNumber())
                .renewalDate(registration.getRenewalDate())
                .status(registration.getStatus())
                .businessName(registration.getBusinessName())
                .payment(payment)
                .build();
    }

    @Override
    @Transactional
    public ApprovalandRejectResponse approveRequest(String businessNumber, ApprovalandRejectRequest comment) {
        return decide(businessNumber, Status.APPROVED, comment.getComment());
    }

    @Override
    @Transactional
    public ApprovalandRejectResponse rejectRequest(String businessNumber, ApprovalandRejectRequest request) {
        return decide(businessNumber, Status.REJECTED, request.getComment());
    }

    private ApprovalandRejectResponse decide(String businessNumber, Status decision, String comment) {
        BusinessRegistration registration = businessRepository.findBybusinessNumber(businessNumber);
        if (registration == null) {
            throw new ResourceNotFoundException("Business not found");
        }
        Inspection inspection = inspectionRepository.findFirstByBusinessRegistrationIdOrderByIdDesc(registration.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No inspection exists for this business"));
        workflowService.changeStatus(inspection, decision, SecurityUtils.getCurrentUserEmail(), comment);
        return ApprovalandRejectResponse.builder()
                .id(registration.getId())
                .comment(comment)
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

        if (com.automation.util.SecurityUtils.canViewAllApplications()) {
            return businessRepository.findAll(pageRequest).map(this::toResponse);
        }

        return businessRepository.findByCreatedBy(getCurrentUser(), pageRequest)
                .map(this::toResponse);
    }

    @Override
    public Page<BusinessRegistrationResponse> getPaginatedBusinesses(int offset, int pageSize) {
        PageRequest pageRequest = PageRequest.of(offset > 0 ? offset - 1 : 0, pageSize, Sort.by(Sort.Direction.DESC, "id"));
        if (com.automation.util.SecurityUtils.canViewAllApplications()) {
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
                .isPayed(businessRegistration.getIsPayed())
                .isRenewal(businessRegistration.isRenewal())
                .build();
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
        User owner = registration.getCreatedBy();
        if (!SecurityUtils.canViewAllApplications() && (owner == null || !owner.getId().equals(getCurrentUser().getId()))) {
            throw new AccessDeniedException("You can only download your own permits");
        }
        return registration.getPermitUrl();
    }
}

