package com.automation.core.commerce.service.serviceImpl;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.declaration.model.IndemnityDeclaration;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.commerce.model.BusinessType;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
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
import org.springframework.core.io.Resource;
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
    private final LocalGovernmentRepository localGovernmentRepository;
    private final WardRepository wardRepository;
    private final ApplicationTrackingRepository trackingRepository;


    @Override
    @Transactional
    public BusinessRegistrationResponse register(
            BusinessRegistrationRequest businessRegistrationRequest) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(businessRegistrationRequest);

        // Validate business number
        if (businessRegistrationRequest.getBusinessNumber() == null ||
                businessRegistrationRequest.getBusinessNumber().isEmpty()) {

            throw new ApiException(HttpStatus.BAD_REQUEST, "Business number is required");
        }

        if (businessRegistrationRequest.getBusinessNumber().length() < 5) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Business number must be at least 5 characters long");
        }

        // Check if business already exists
        BusinessRegistration businessRegistration =
                businessRepository.findBybusinessNumber(
                        businessRegistrationRequest.getBusinessNumber()
                );

        if (businessRegistration != null) {
            throw new ApiException(HttpStatus.CONFLICT, "A business with this business number is already registered");
        }

        LocalGovernment lga = requireLga(businessRegistrationRequest.getLocalGovernmentId());
        Ward ward = requireWardIn(businessRegistrationRequest.getWardId(), lga);
        BusinessType category = requireActiveCategory(businessRegistrationRequest.getBusinessTypeId());

        // Create business registration
        businessRegistration = new BusinessRegistration();
        businessRegistration.setLocalGovernment(lga);
        businessRegistration.setWard(ward);
        businessRegistration.setBusinessType(category);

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
                businessRegistration.getId(), businessRegistration.getCreatedBy(), inspection, businessRegistration.getEmail(),
                declaration);

        BusinessRegistrationResponse response = toResponse(businessRegistration);
        response.setPayment(payment);
        return response;
    }


    @Override
    @Transactional(readOnly = true)
    public List<BusinessRegistrationResponse> getRegisteredBusiness() {
        List<BusinessRegistration> businessRegistrations;
        if (com.automation.util.SecurityUtils.canViewAllApplications()) {
            businessRegistrations = businessRepository.findAll();
        } else {
            businessRegistrations = businessRepository.findByCreatedByOrderByCreatedAtDesc(getCurrentUser());
        }
        return businessRegistrations.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public BusinessRegistrationResponse verifyBusiness(String businessNumber) {
        BusinessRegistration businessRegistration = businessRepository.findBybusinessNumber(businessNumber);
        if (businessRegistration == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No business is registered with this business number");
        }
        BusinessRegistrationResponse response = toResponse(businessRegistration);
        // The permit is valid only while the newest approved one (registration or renewal) is active
        PermitStatus permitStatus = trackingRepository.findFirstByServiceIdInAndApplicationIdAndCurrentStatusOrderByCreatedAtDesc(
                        List.of(ServiceType.COMMERCE_BUSINESS.name(), ServiceType.COMMERCE_BUSINESS_RENEWAL.name()),
                        businessRegistration.getId(), ApplicationStatus.APPROVED)
                .map(PermitRegistryService::statusOf)
                .orElse(businessRegistration.getStatus() == Status.APPROVED ? PermitStatus.ACTIVE : null);
        response.setPermitStatus(permitStatus);
        response.setPermitValid(businessRegistration.getStatus() == Status.APPROVED && permitStatus == PermitStatus.ACTIVE);
        return response;
    }

    @Override
    @Transactional
    public BusinessRenewalResponse renewBusiness(BusinessRenewalRequest businessRenewalRequest) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(businessRenewalRequest);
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
                registration.getId(), user, inspection, registration.getEmail(), declaration);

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
    @Transactional(readOnly = true)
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
    @Transactional(readOnly = true)
    public Page<BusinessRegistrationResponse> getPaginatedBusinesses(int offset, int pageSize) {
        PageRequest pageRequest = PageRequest.of(offset > 0 ? offset - 1 : 0, pageSize, Sort.by(Sort.Direction.DESC, "id"));
        if (com.automation.util.SecurityUtils.canViewAllApplications()) {
            return businessRepository.findAll(pageRequest).map(this::toResponse);
        }

        return businessRepository.findByCreatedBy(getCurrentUser(), pageRequest)
                .map(this::toResponse);
    }

    private BusinessRegistrationResponse toResponse(BusinessRegistration businessRegistration) {
        LocalGovernment lga = businessRegistration.getLocalGovernment();
        Ward ward = businessRegistration.getWard();
        BusinessType category = businessRegistration.getBusinessType();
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
                .localGovernmentId(lga == null ? null : lga.getId())
                .localGovernmentName(lga == null ? null : lga.getName())
                .wardId(ward == null ? null : ward.getId())
                .wardName(ward == null ? null : ward.getName())
                .businessTypeId(category == null ? null : category.getId())
                .businessTypeName(category == null ? null : category.getName())
                .build();
    }

    private LocalGovernment requireLga(String id) {
        if (id == null || id.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select the local government area where the business operates");
        }
        return localGovernmentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The selected local government area does not exist"));
    }

    private Ward requireWardIn(String id, LocalGovernment lga) {
        if (id == null || id.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select the ward where the business operates");
        }
        Ward ward = wardRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The selected ward does not exist"));
        if (ward.getLocalGovernment() == null || !lga.getId().equals(ward.getLocalGovernment().getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The selected ward is not in " + lga.getName());
        }
        return ward;
    }

    private BusinessType requireActiveCategory(Long id) {
        if (id == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select a business category");
        }
        BusinessType category = businessTypeRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The selected business category does not exist"));
        if (!category.isActive()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The business category '" + category.getName() + "' is no longer offered");
        }
        return category;
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext()
                .getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public Resource getPermit(String businessNumber) {
        BusinessRegistration registration = businessRepository.findBybusinessNumber(businessNumber);
        if (registration == null) {
            throw new ResourceNotFoundException("Permit not found for the given business number");
        }
        User user = getCurrentUser();
        User owner = registration.getCreatedBy();
        if (!SecurityUtils.canViewAllApplications() && (owner == null || !owner.getId().equals(user.getId()))) {
            throw new AccessDeniedException("You can only download your own permits");
        }
        // Same rules as GET /api/tracking/{trackingReference}/permit, for the newest registration or renewal
        return workflowService.getLatestPermit(ServiceType.COMMERCE_BUSINESS, ServiceType.COMMERCE_BUSINESS_RENEWAL,
                registration.getId(), registration.getStatus() == Status.APPROVED ? registration.getPermitUrl() : null, user);
    }
}

