package com.automation.core.transport.service.serviceImpl;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.declaration.model.IndemnityDeclaration;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.inspection.service.review.DocumentFile;
import com.automation.core.lga.service.LocationResolver;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.transport.dto.request.VehicleLicenceRenewalRequest;
import com.automation.core.transport.dto.request.VehicleLicenceRequest;
import com.automation.core.transport.dto.response.VehicleLicenceResponse;
import com.automation.core.transport.dto.response.VehicleLicenceSummaryResponse;
import com.automation.core.transport.model.CommercialVehicleLicence;
import com.automation.core.transport.repository.CommercialVehicleLicenceRepository;
import com.automation.core.transport.service.VehicleLicenceService;
import com.automation.util.SecurityUtils;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Commercial vehicle licences (Ministry of Transportation). Applying and renewing open the application through
 * {@link ApplicationWorkflowService}, which takes payment, review and approval from there, and issues the licence.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleLicenceServiceImpl implements VehicleLicenceService {

    static final String NOT_FOUND = "Vehicle licence not found";
    private static final Set<String> SORTABLE = Set.of("id", "createdAt", "applicationDate", "status", "plateNumber",
            "ownerName", "expiresAt");

    private final CommercialVehicleLicenceRepository repository;
    private final TransportDocumentService documents;
    private final InspectionRepository inspectionRepository;
    private final ApplicationWorkflowService workflowService;
    private final LocationResolver locationResolver;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public VehicleLicenceResponse apply(VehicleLicenceRequest request, Map<String, MultipartFile> files) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(request);
        checkRequest(request);
        LocationResolver.Location location = locationResolver.require(request.getLocalGovernmentId(), request.getWardId(), "the vehicle");
        // Refuse a bad, unknown or missing file before anything is saved
        List<TransportDocumentService.Checked> checked = documents.check(files, false);
        User user = currentUser();
        String plate = plate(request.getPlateNumber());

        CommercialVehicleLicence licence = repository.findByPlateNumber(plate)
                .map(existing -> reapply(existing, user))
                .orElseGet(CommercialVehicleLicence::new);
        licence.setOwnerName(request.getOwnerName().strip());
        licence.setOwnerPhone(request.getOwnerPhone().strip());
        licence.setOwnerEmail(blankToNull(request.getOwnerEmail()));
        licence.setOwnerAddress(request.getOwnerAddress().strip());
        licence.setLocalGovernment(location.localGovernment());
        licence.setWard(location.ward());
        licence.setVehicleCategory(request.getVehicleCategory());
        licence.setPlateNumber(plate);
        licence.setChassisNumber(request.getChassisNumber().strip().toUpperCase(Locale.ROOT));
        licence.setEngineNumber(request.getEngineNumber().strip().toUpperCase(Locale.ROOT));
        licence.setMake(request.getMake().strip());
        licence.setModel(request.getModel().strip());
        licence.setYearOfManufacture(request.getYearOfManufacture());
        licence.setColour(blankToNull(request.getColour()));
        licence.setSeatingCapacity(request.getSeatingCapacity());
        licence.setRoute(blankToNull(request.getRoute()));
        licence.setMotorPark(blankToNull(request.getMotorPark()));
        licence.setUnionName(blankToNull(request.getUnionName()));
        licence.setApplicationDate(LocalDate.now());
        licence.setStatus(Status.PENDING);
        licence.setIsPayed(false);
        licence.setComment(null);
        licence.setRejectionDate(null);
        licence.setCreatedBy(user);
        licence = repository.save(licence);
        documents.store(licence, checked);

        ApplicationPaymentInfo payment = open(licence, ServiceType.TRANSPORT_VEHICLE_LICENCE, "TRANSPORT", user, declaration);
        VehicleLicenceResponse response = toResponse(licence, true);
        response.setPayment(payment);
        return response;
    }

    /** The plate is already on record: only its own applicant may apply again, and only after a rejection. */
    private static CommercialVehicleLicence reapply(CommercialVehicleLicence existing, User user) {
        if (existing.getStatus() == Status.REJECTED && isOwner(existing, user)) {
            return existing;
        }
        if (existing.getStatus() == Status.APPROVED && isOwner(existing, user)) {
            throw new ApiException(HttpStatus.CONFLICT, "This vehicle is already licensed (" + existing.getLicenceNumber()
                    + "). Renew the licence instead");
        }
        throw new ApiException(HttpStatus.CONFLICT, isOwner(existing, user)
                ? "You already have an application for this plate number in progress"
                : "This plate number is already registered. Contact the Ministry of Transportation if it is yours");
    }

    @Override
    @Transactional
    public VehicleLicenceResponse renew(Long id, VehicleLicenceRenewalRequest request, Map<String, MultipartFile> files) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(request);
        User user = currentUser();
        CommercialVehicleLicence licence = find(id);
        if (!isOwner(licence, user)) {
            throw new AccessDeniedException("You can only renew your own licence");
        }
        if (licence.getStatus() != Status.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an approved licence can be renewed");
        }
        List<TransportDocumentService.Checked> checked = documents.check(files, true);

        if (!isBlank(request.getRoute())) licence.setRoute(request.getRoute().strip());
        if (!isBlank(request.getMotorPark())) licence.setMotorPark(request.getMotorPark().strip());
        if (!isBlank(request.getUnionName())) licence.setUnionName(request.getUnionName().strip());
        licence.setStatus(Status.PENDING);
        licence.setIsPayed(false);
        licence.setComment(null);
        licence.setRenewedAt(LocalDateTime.now());
        repository.save(licence);
        documents.store(licence, checked);

        ApplicationPaymentInfo payment = open(licence, ServiceType.TRANSPORT_VEHICLE_LICENCE_RENEWAL, "TRANSPORT RENEWAL", user, declaration);
        VehicleLicenceResponse response = toResponse(licence, true);
        response.setPayment(payment);
        return response;
    }

    /** The schema allows one inspection per licence, so a renewal or a new attempt reopens it; tracking keeps the history. */
    private ApplicationPaymentInfo open(CommercialVehicleLicence licence, ServiceType type, String source, User user,
                                        ApplicationDeclaration declaration) {
        Inspection inspection = inspectionRepository.findFirstByCommercialVehicleLicenceIdOrderByIdDesc(licence.getId())
                .orElseGet(Inspection::new);
        inspection.setSourceService(source);
        inspection.setApplicantName(licence.getOwnerName());
        inspection.setApplicationType(licence.getVehicleCategory().name());
        inspection.setCommercialVehicleLicence(licence);
        return workflowService.open(type, licence.getId(), user, inspection, licence.getOwnerEmail(), declaration);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<VehicleLicenceResponse> list(int page, int size, String sortBy, String sortDir, Status status) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page must be 0 or more and size between 1 and 100");
        }
        String property = SORTABLE.contains(sortBy) ? sortBy : "id";
        Sort sort = "asc".equalsIgnoreCase(sortDir) ? Sort.by(property).ascending() : Sort.by(property).descending();
        PageRequest pageable = PageRequest.of(page, size, sort);
        Page<CommercialVehicleLicence> result;
        if (SecurityUtils.canViewAllApplications()) {
            result = status == null ? repository.findAll(pageable) : repository.findByStatus(status, pageable);
        } else {
            User user = currentUser();
            result = status == null ? repository.findByCreatedBy(user, pageable)
                    : repository.findByStatusAndCreatedBy(status, user, pageable);
        }
        return result.map(licence -> toResponse(licence, false));
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleLicenceResponse get(Long id) {
        return toResponse(findVisible(id), true);
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleLicenceSummaryResponse summary() {
        if (SecurityUtils.canViewAllApplications()) {
            return new VehicleLicenceSummaryResponse(repository.count(), repository.countByStatus(Status.PENDING),
                    repository.countByStatus(Status.REVIEWED), repository.countByStatus(Status.APPROVED),
                    repository.countByStatus(Status.REJECTED));
        }
        User user = currentUser();
        return new VehicleLicenceSummaryResponse(repository.countByCreatedBy(user),
                repository.countByStatusAndCreatedBy(Status.PENDING, user),
                repository.countByStatusAndCreatedBy(Status.REVIEWED, user),
                repository.countByStatusAndCreatedBy(Status.APPROVED, user),
                repository.countByStatusAndCreatedBy(Status.REJECTED, user));
    }

    @Override
    @Transactional
    public void review(Long id, String comment) {
        workflowService.changeStatus(inspectionOf(id), Status.REVIEWED, SecurityUtils.getCurrentUserEmail(), comment);
    }

    @Override
    @Transactional
    public void approve(Long id, String comment) {
        SecurityUtils.requireSuperAdmin(SecurityUtils.FINAL_APPROVAL_DENIED);
        workflowService.changeStatus(inspectionOf(id), Status.APPROVED, SecurityUtils.getCurrentUserEmail(), comment);
    }

    @Override
    @Transactional
    public void reject(Long id, String comment) {
        if (isBlank(comment)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Give the reason for rejecting");
        }
        workflowService.changeStatus(inspectionOf(id), Status.REJECTED, SecurityUtils.getCurrentUserEmail(), comment);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentFile document(Long id, String documentId) {
        return documents.open(findVisible(id).getId(), documentId);
    }

    @Override
    @Transactional(readOnly = true)
    public Resource licence(Long id) {
        CommercialVehicleLicence licence = findVisible(id);
        // Same rules as GET /api/tracking/{trackingReference}/permit, for the newest licence or renewal
        return workflowService.getLatestPermit(ServiceType.TRANSPORT_VEHICLE_LICENCE,
                ServiceType.TRANSPORT_VEHICLE_LICENCE_RENEWAL, licence.getId(), null, currentUser());
    }

    private Inspection inspectionOf(Long id) {
        find(id);
        return inspectionRepository.findFirstByCommercialVehicleLicenceIdOrderByIdDesc(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No inspection exists for this licence"));
    }

    private CommercialVehicleLicence find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    /** The licence, for its applicant or for staff who see everyone's applications. */
    private CommercialVehicleLicence findVisible(Long id) {
        CommercialVehicleLicence licence = find(id);
        if (!SecurityUtils.canViewAllApplications() && !isOwner(licence, currentUser())) {
            throw new AccessDeniedException("You can only view your own licences");
        }
        return licence;
    }

    private static boolean isOwner(CommercialVehicleLicence licence, User user) {
        return licence.getCreatedBy() != null && licence.getCreatedBy().getId().equals(user.getId());
    }

    private User currentUser() {
        return userRepository.findByEmail(SecurityUtils.getCurrentUserEmail())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    // --- validation ---

    static void checkRequest(VehicleLicenceRequest r) {
        require(r.getOwnerName(), "the owner's name");
        require(r.getOwnerPhone(), "the owner's phone number");
        require(r.getOwnerAddress(), "the owner's address");
        if (r.getVehicleCategory() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose the vehicle category");
        }
        require(r.getPlateNumber(), "the plate number");
        require(r.getChassisNumber(), "the chassis number");
        require(r.getEngineNumber(), "the engine number");
        require(r.getMake(), "the vehicle make");
        require(r.getModel(), "the vehicle model");
        int thisYear = Year.now().getValue();
        if (r.getYearOfManufacture() == null || r.getYearOfManufacture() < 1950 || r.getYearOfManufacture() > thisYear + 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the year of manufacture, between 1950 and " + (thisYear + 1));
        }
        if (r.getSeatingCapacity() != null && (r.getSeatingCapacity() < 1 || r.getSeatingCapacity() > 100)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The seating capacity must be between 1 and 100");
        }
        String plate = plate(r.getPlateNumber());
        if (plate.length() > 20) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The plate number must be 20 characters or fewer");
        }
    }

    private static void require(String value, String what) {
        if (isBlank(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter " + what);
        }
    }

    /** Upper case without spaces, so "abc 123 xy" and "ABC123XY" are the same plate. */
    static String plate(String value) {
        return value.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value.strip();
    }

    // --- responses ---

    private VehicleLicenceResponse toResponse(CommercialVehicleLicence l, boolean details) {
        VehicleLicenceResponse.VehicleLicenceResponseBuilder b = VehicleLicenceResponse.builder()
                .id(l.getId())
                .licenceNumber(l.getLicenceNumber())
                .ownerName(l.getOwnerName())
                .ownerPhone(l.getOwnerPhone())
                .ownerEmail(l.getOwnerEmail())
                .ownerAddress(l.getOwnerAddress())
                .localGovernmentId(l.getLocalGovernment() == null ? null : l.getLocalGovernment().getId())
                .localGovernment(l.getLocalGovernment() == null ? null : l.getLocalGovernment().getName())
                .wardId(l.getWard() == null ? null : l.getWard().getId())
                .ward(l.getWard() == null ? null : l.getWard().getName())
                .vehicleCategory(l.getVehicleCategory())
                .plateNumber(l.getPlateNumber())
                .chassisNumber(l.getChassisNumber())
                .engineNumber(l.getEngineNumber())
                .make(l.getMake())
                .model(l.getModel())
                .yearOfManufacture(l.getYearOfManufacture())
                .colour(l.getColour())
                .seatingCapacity(l.getSeatingCapacity())
                .route(l.getRoute())
                .motorPark(l.getMotorPark())
                .unionName(l.getUnionName())
                .status(l.getStatus())
                .isPayed(l.getIsPayed())
                .comment(l.getComment())
                .applicationDate(l.getApplicationDate())
                .approvalDate(l.getApprovalDate())
                .rejectionDate(l.getRejectionDate())
                .expiresAt(l.getExpiresAt())
                .renewedAt(l.getRenewedAt())
                .createdAt(l.getCreatedAt())
                .expired(l.getStatus() == Status.APPROVED && l.getExpiresAt() != null
                        && l.getExpiresAt().isBefore(LocalDateTime.now()));
        if (details) {
            b.documents(documents.describe(l.getId()));
            inspectionRepository.findFirstByCommercialVehicleLicenceIdOrderByIdDesc(l.getId())
                    .ifPresent(inspection -> b.description(inspection.getDescription()));
        }
        return b.build();
    }
}
