package com.automation.core.lands.service.serviceImpl;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.declaration.model.IndemnityDeclaration;
import org.springframework.transaction.annotation.Transactional;
import com.automation.core.lands.dto.response.LandSubmissionResponse;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import com.automation.core.commerce.dto.response.BusinessSummaryResponse;
import com.automation.core.commerce.dto.response.LandApplicationSummaryResponse;
import com.automation.util.SecurityUtils;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.tracking.enums.ActionType;

import com.automation.core.inspection.model.Inspection;
import com.automation.core.lands.dto.request.CustomaryAllocationRequest;
import com.automation.core.lands.dto.request.LandApplicationRequest;
import com.automation.core.lands.dto.request.StatutoryApplicationRequest;
import com.automation.core.lands.dto.response.CustomaryAllocationResponse;
import com.automation.core.lands.dto.response.LandApplicationResponse;
import com.automation.core.lands.dto.response.StatutoryApplicationResponse;
import com.automation.core.lands.model.CustomaryAllocationApplication;
import com.automation.core.lands.model.LandDocument;
import com.automation.core.lands.model.LandApplication;
import com.automation.core.lands.model.StatutoryAllocation;
import com.automation.core.lands.model.StatutoryAllocationApplication;
import com.automation.core.lands.repository.CustomaryAllocationRepository;
import com.automation.core.lands.repository.LandApplicationRepository;
import com.automation.core.lands.repository.StatutoryAllocationRepository;
import com.automation.core.lands.repository.StatutoryApplicationRepository;
import com.automation.core.lands.service.service.LandApplicationService;
import com.automation.core.lands.service.service.StorageService;
import com.automation.util.enums.GlobalStatus;
import com.automation.util.enums.LandApplicationType;
import com.automation.util.enums.ReportType;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import org.springframework.data.domain.Sort;

import java.util.*;
import java.util.stream.Collectors;

import static org.springframework.data.jpa.domain.AbstractPersistable_.id;


@Service
public class LandApplicationServiceImpl implements LandApplicationService {

    private final LandApplicationRepository landApplicationRepository;
    private final StatutoryApplicationRepository statutoryApplicationRepository;
    private final StorageService storageService;
    private final CustomaryAllocationRepository customaryAllocationRepository;
    private final UserRepository userRepository;
    private final ApplicationWorkflowService workflowService;
    private final StatutoryAllocationRepository statutoryAllocationRepositoryAlloc;
    private final LandDocumentService landDocuments;

    public LandApplicationServiceImpl(
            LandApplicationRepository landApplicationRepository,
            StatutoryApplicationRepository statutoryApplicationRepository,
            @Qualifier("cloudStorageService") StorageService storageService,
            CustomaryAllocationRepository customaryAllocationRepository,
            UserRepository userRepository,
            ApplicationWorkflowService workflowService,
            StatutoryAllocationRepository statutoryAllocationRepositoryAlloc,
            LandDocumentService landDocuments) {

        this.landApplicationRepository = landApplicationRepository;
        this.statutoryApplicationRepository = statutoryApplicationRepository;
        this.storageService = storageService;
        this.customaryAllocationRepository = customaryAllocationRepository;
        this.userRepository = userRepository;
        this.workflowService = workflowService;
        this.statutoryAllocationRepositoryAlloc =
                statutoryAllocationRepositoryAlloc;
        this.landDocuments = landDocuments;
    }

    private static final Map<String, String> REQUIRED_DOCUMENTS = new HashMap<>() {{
        put("passport_photos", "Two Passport Photographs");
        put("tax_clearances", "Tax Clearances");
        put("declaration_of_age", "Declaration of Age");
        put("administrative_charges", "Administrative Charges");
        put("fee_receipt", "Processing Fees");
        put("naturalization_doc", "Naturalization Documents");
        put("oath_decorations", "Oath Decorations");
    }};

    private static final Map<String, String> CUST_REQUIRED_DOCUMENTS = new HashMap<>(){{
        put("passport_photos", "Two Passport Photographs");
        put("tax_clearances", "Tax Clearances");
        put("affidavits", "Affidavits");
        put("community_consent_letters", "Community Consent Letters");
        put("development_sketches", "Development Sketches");
    }};

    @Override
    @Transactional
    public LandSubmissionResponse submitCustomaryApplication(CustomaryAllocationRequest request, Map<String, MultipartFile> files) throws IOException {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(request);
        // Refuse a bad or unknown file before anything is saved
        List<CheckedDocument> checked = checkCustomaryFiles(files);

        CustomaryAllocationApplication entity = new CustomaryAllocationApplication();
        entity.setFirstName(request.getFirstName());
        entity.setLastName(request.getLastName());
        entity.setApplicationDate(LocalDate.now());
        entity.setApplicationFeeAmount(request.getApplicationFeeAmount());
        entity.setLandPurpose(request.getLandPurpose());
        entity.setCommunityConsentDate(request.getCommunityConsentDate());
        entity.setCommunityLeaderTitle(request.getCommunityLeaderTitle());
        entity.setEmail(request.getEmail());
        entity.setGender(request.getGender());
        entity.setHomeAddress(request.getHomeAddress());
        entity.setLga(request.getLga());
        entity.setMaritalStatus(request.getMaritalStatus());
        entity.setNationality(request.getNationality());
        entity.setOccupation(request.getOccupation());
        entity.setPhoneNumber(request.getPhoneNumber());
        entity.setStateOfOrigin(request.getStateOfOrigin());
        entity.setTownOrArea(request.getTownOrArea());
        entity.setPurposeDetail(request.getPurposeDetail());
        entity.setStatus(Status.PENDING);
        entity.setIsPayed(false);
        entity.setCreatedBy(getCurrentUser());
        entity = customaryAllocationRepository.save(entity);

        Map<String, String> uploadResults = new HashMap<>();
        for (CheckedDocument document : checked) {
            landDocuments.storeCustomary(entity, document.field(), document.file(), document.checked());
            uploadResults.put(document.sentAs(), "Uploaded Successfully");
        }
        customaryAllocationRepository.save(entity);

        return new LandSubmissionResponse(entity.getId(), uploadResults, openCustomary(entity, declaration));
    }

    @Override
    @Transactional
    public LandSubmissionResponse submitStatutoryApplication(StatutoryApplicationRequest request, Map<String, MultipartFile> files) throws IOException {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(request);
        StatutoryAllocationApplication entity = new StatutoryAllocationApplication();
        entity.setFirstName(request.getFirstName());
        entity.setLastName(request.getLastName());
        entity.setApplicationDate(LocalDate.now());
        entity.setApplicationFeeAmount(request.getApplicationFeeAmount());
        entity.setApplicationNo(request.getApplicationNo());
        entity.setApplicationFeeType(request.getApplicationFeeType());
        entity.setAssignedDate(request.getAssignedDate());
        entity.setGender(request.getGender());
        entity.setHomeAddress(request.getHomeAddress());
        entity.setLga(request.getLga());
        entity.setMaritalStatus(request.getMaritalStatus());
        entity.setNationality(request.getNationality());
        entity.setOccupation(request.getOccupation());
        entity.setPhoneNumber(request.getPhoneNumber());
        entity.setStateOfOrigin(request.getStateOfOrigin());
        entity.setTownOrArea(request.getTownOrArea());
        entity.setExistingLandLocation(request.getExistingLandLocation());
        entity.setAcquiringAuthority(request.getAcquiringAuthority());
        entity.setOwnsStateLand(request.getOwnsStateLand());
        entity.setIsLandDeveloped(request.getIsLandDeveloped());
        entity.setOtherFeesBreakdown(request.getOtherFeesBreakdown());
        entity.setIsAssignorOrAssignee(request.getIsAssignorOrAssignee());
        entity.setStatus(Status.PENDING);
        entity.setIsPayed(false);
        entity = statutoryApplicationRepository.save(entity);

        Map<String, String> uploadResults = new HashMap<>();
        if (files != null) {
            for (Map.Entry<String, MultipartFile> entry : files.entrySet()) {
                String fieldName = entry.getKey();
                MultipartFile file = entry.getValue();
                if (file != null && !file.isEmpty()) {
                    String url = storageService.store(file, entity.getId(), fieldName);
                    uploadResults.put(fieldName, "Uploaded Successfully");
                    switch (fieldName) {
                        case "passportPhoto" -> entity.setPassportPhotos(url);
                        case "taxClearance" -> entity.setTaxClearances(url);
                        case "feeReceipt" -> entity.setFeeReceipt(url);
                        case "ageDeclaration" -> entity.setDeclarationOfAge(url);
                        case "naturalizationDoc" -> entity.setNaturalizationDoc(url);
                        case "oathDeclaration" -> entity.setOathDeclaration(url);
                    }
                }
            }
        }
        statutoryApplicationRepository.save(entity);

        return new LandSubmissionResponse(entity.getId(), uploadResults, openStatutory(entity, declaration));
    }

    @Override
    public List<LandApplicationResponse> getByTypeAndDate(LandApplicationType type, LocalDate start, LocalDate end) {
        List<LandApplication> applications = landApplicationRepository.findByApplicationTypeAndApplicationDateBetween(
                type, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        return applications.stream().map(landApplication -> LandApplicationResponse.builder()
                .id(landApplication.getId())
                .applicantEmail(landApplication.getApplicantEmail())
                .approvalDate(landApplication.getApprovalDate())
                .administrativeCharges(landApplication.getAdministrativeCharges())
                .applicationDate(landApplication.getApplicationDate())
                .certificateUrl(landApplication.getCertificateUrl())
                .applicationType(landApplication.getApplicationType())
                .status(landApplication.getStatus())
                .districtHeadLetter(landApplication.getDistrictHeadLetter())
                .documents(landApplication.getDocuments())
                .processingFees(landApplication.getProcessingFees())
                .declarationOfAge(landApplication.getDeclarationOfAge())
                .localGovernmentConfirmationLetter(landApplication.getLocalGovernmentConfirmationLetter())
                .taxClearances(landApplication.getTaxClearances())
                .certificateUrl(landApplication.getCertificateUrl())
                .build()).collect(Collectors.toList());
    }

    @Override
    public List<LandApplicationResponse> getFilteredReport(LandApplicationType type, String applicantName, ReportType reportType,
                                                           LocalDate startDate, LocalDate endDate) {
        List<LandApplication> applications = landApplicationRepository.findByApplicationTypeAndApplicationDateBetween(
                type, startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay());
        if (applicantName != null && !applicantName.isEmpty()) {
            applications = applications.stream()
                    .filter(app -> app.getApplicantName().equalsIgnoreCase(applicantName))
                    .toList();
        }

        switch (reportType) {
            case DAILY:
                return applications.stream().map(this::mapToResponse).toList();
            case MONTHLY:
                return applications.stream()
                        .collect(Collectors.groupingBy(app -> YearMonth.from(app.getApplicationDate())))
                        .entrySet().stream()
                        .flatMap(entry -> entry.getValue().stream().map(this::mapToResponse))
                        .toList();
            case YEARLY:
                return applications.stream()
                        .collect(Collectors.groupingBy(app -> app.getApplicationDate().getYear()))
                        .entrySet().stream()
                        .flatMap(entry -> entry.getValue().stream().map(this::mapToResponse))
                        .toList();
            default:
                throw new IllegalArgumentException("Unsupported Report Type");
        }
    }

    @Override
    public List<StatutoryApplicationResponse> getAllStatutoryAllocations() {
        List<StatutoryAllocationApplication> response;
        if (com.automation.util.SecurityUtils.canViewAllApplications()) {
            response = statutoryApplicationRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        } else {
            String email = com.automation.util.SecurityUtils.getCurrentUserEmail();
            response = statutoryApplicationRepository.findByEmail(email);
        }
        return response.stream().map(statutoryAllocationApplication -> StatutoryApplicationResponse.builder()
                .id(statutoryAllocationApplication.getId())
                .applicationNo(statutoryAllocationApplication.getApplicationNo())
                .acquiringAuthority(statutoryAllocationApplication.getAcquiringAuthority())
                .applicationFeeAmount(statutoryAllocationApplication.getApplicationFeeAmount())
                .firstName(statutoryAllocationApplication.getFirstName())
                .lastName(statutoryAllocationApplication.getLastName())
                .assigneeNameAndAddress(statutoryAllocationApplication.getAssigneeNameAndAddress())
                .luacNo(statutoryAllocationApplication.getLuacNo())
                .compensationStatus(statutoryAllocationApplication.getCompensationStatus())
                .applicationDate(statutoryAllocationApplication.getApplicationDate())
                .phoneNumber(statutoryAllocationApplication.getPhoneNumber())
                .title(statutoryAllocationApplication.getTitle())
                .titleOther(statutoryAllocationApplication.getTitleOther())
                .stateOfOrigin(statutoryAllocationApplication.getStateOfOrigin())
                .nationality(statutoryAllocationApplication.getNationality())
                .placeOfBirth(statutoryAllocationApplication.getPlaceOfBirth())
                .gpsAccuracy(statutoryAllocationApplication.getGpsAccuracy())
                .lga(statutoryAllocationApplication.getLga())
                .status(statutoryAllocationApplication.getStatus())
                .existingTitleNo(statutoryAllocationApplication.getExistingTitleNo())
                .existingLandLocation(statutoryAllocationApplication.getExistingLandLocation())
                .isAssignorOrAssignee(statutoryAllocationApplication.getIsAssignorOrAssignee())
                .plotType(statutoryAllocationApplication.getPlotType())
                .plotTypeDetail(statutoryAllocationApplication.getPlotTypeDetail())
                .longitude(statutoryAllocationApplication.getLongitude())
                .latitude(statutoryAllocationApplication.getLatitude())
                .altitude(statutoryAllocationApplication.getAltitude())
                .compensationPartPayment(statutoryAllocationApplication.getCompensationPartPayment())
                .ownsStateLand(statutoryAllocationApplication.getOwnsStateLand())
                .email(statutoryAllocationApplication.getEmail())
                .gender(statutoryAllocationApplication.getGender())
                .homeAddress(statutoryAllocationApplication.getHomeAddress())
                .passportPhoto(statutoryAllocationApplication.getPassportPhotos())
                .taxClearance(statutoryAllocationApplication.getTaxClearances())
                .feeReceipt(statutoryAllocationApplication.getFeeReceipt())
                .ageDeclaration(statutoryAllocationApplication.getDeclarationOfAge())
                .naturalizationDoc(statutoryAllocationApplication.getNaturalizationDoc())
                .oathDeclaration(statutoryAllocationApplication.getOathDeclaration())
                .swornDeclaration(statutoryAllocationApplication.getSwornDeclaration())
                .acquiringAuthority(statutoryAllocationApplication.getAcquiringAuthority())
                .proposedInvestment(statutoryAllocationApplication.getProposedInvestment())
                .dateOfBirth(statutoryAllocationApplication.getDateOfBirth())
                .declarationDate(statutoryAllocationApplication.getDeclarationDate())
                .investmentFinancing(statutoryAllocationApplication.getInvestmentFinancing())
                .memorandumArticlesPath(statutoryAllocationApplication.getMemorandumArticlesPath())
                .townOrArea(statutoryAllocationApplication.getTownOrArea())
                .applicationFeeType(statutoryAllocationApplication.getApplicationFeeType())
                .previousAcquisitionDate(statutoryAllocationApplication.getPreviousAcquisitionDate())
                .plotSizeOther(statutoryAllocationApplication.getPlotSizeOther())
                .residentialBuildingType(statutoryAllocationApplication.getResidentialBuildingType())
                .nationalityOther(statutoryAllocationApplication.getNationalityOther())
                .maritalStatus(statutoryAllocationApplication.getMaritalStatus())
                .occupation(statutoryAllocationApplication.getOccupation())
                .assignedDate(statutoryAllocationApplication.getAssignedDate())
                .isLandDeveloped(statutoryAllocationApplication.getIsLandDeveloped()).build()
        ).collect(Collectors.toList());
    }

    @Override
    public List<CustomaryAllocationResponse> getAllCustomaryAllocations() {
        List<CustomaryAllocationApplication> customaryAllocationApplications;
        if (SecurityUtils.canViewAllApplications()) {
            customaryAllocationApplications = customaryAllocationRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        } else {
            User currentUser = getCurrentUser();
            customaryAllocationApplications =  customaryAllocationRepository.findByCreatedByOrderByCreatedAtDesc(currentUser);
        }
        return customaryAllocationApplications.stream().map(customaryAllocation -> CustomaryAllocationResponse.builder()
                .id(customaryAllocation.getId())
                .firstName(customaryAllocation.getFirstName())
                .lastName(customaryAllocation.getLastName())
                .applicantTitle(customaryAllocation.getApplicantTitle())
                .applicationFeeAmount(customaryAllocation.getApplicationFeeAmount())
                .communityConsentDate(customaryAllocation.getCommunityConsentDate())
                .applicationDate(submittedOn(customaryAllocation))
                .dateOfBirth(customaryAllocation.getDateOfBirth())
                .gender(customaryAllocation.getGender())
                .homeAddress(customaryAllocation.getHomeAddress())
                .landPurpose(customaryAllocation.getLandPurpose())
                .occupation(customaryAllocation.getOccupation())
                .townOrArea(customaryAllocation.getTownOrArea())
                .applicantTitle(customaryAllocation.getApplicantTitle())
                .stateOfOrigin(customaryAllocation.getStateOfOrigin())
                .email(customaryAllocation.getEmail())
                .maritalStatus(customaryAllocation.getMaritalStatus())
                .lga(customaryAllocation.getLga())
                .status(customaryAllocation.getStatus())
                .passportPhoto(customaryAllocation.getPassportPhoto())
                .taxClearance(customaryAllocation.getTaxClearance())
                .affidavit(customaryAllocation.getAffidavit())
                .communityConsent(customaryAllocation.getCommunityConsent())
                .proposedBuildingType(customaryAllocation.getProposedBuildingType())
                .proposedDevelopmentCost(customaryAllocation.getProposedDevelopmentCost())
                .landPurpose(customaryAllocation.getLandPurpose())
                .existingLandLocation(customaryAllocation.getExistingLandLocation())
                .purposeDetail(customaryAllocation.getPurposeDetail())
                .latitude(customaryAllocation.getLatitude())
                .longitude(customaryAllocation.getLongitude())
                .altitude(customaryAllocation.getAltitude())
                .developmentSketch(customaryAllocation.getDevelopmentSketch())
                .nationality(customaryAllocation.getNationality()).build()
        ).collect(Collectors.toList());
    }

    /** The saved application date; older records without one fall back to the day they were created. */
    private static LocalDate submittedOn(CustomaryAllocationApplication application) {
        if (application.getApplicationDate() != null) {
            return application.getApplicationDate();
        }
        return application.getCreatedAt() == null ? null : application.getCreatedAt().toLocalDate();
    }

    @Override
    public LandApplicationSummaryResponse getAllStatutorySummary() {
        LandApplicationSummaryResponse environment = new LandApplicationSummaryResponse();
        environment.setTotalApproved((int) statutoryAllocationRepositoryAlloc.countByStatus(Status.APPROVED));
        environment.setTotalRejected((int) statutoryAllocationRepositoryAlloc.countByStatus(Status.REJECTED));
        environment.setTotalPending((int) statutoryAllocationRepositoryAlloc.countByStatus(Status.PENDING));
        environment.setTotalReviewed((int) statutoryAllocationRepositoryAlloc.countByStatus(Status.REVIEWED));
        environment.setTotalAppliedRequest(Math.toIntExact(statutoryAllocationRepositoryAlloc.count()));
        return environment;
    }

    @Override
    public LandApplicationSummaryResponse getAllCustomarySummary() {
        User user = getCurrentUser();
        LandApplicationSummaryResponse customaryAllocationApplication = new LandApplicationSummaryResponse();
        customaryAllocationApplication.setTotalApproved((int) customaryAllocationRepository.countByStatus(Status.APPROVED));
        customaryAllocationApplication.setTotalRejected((int) customaryAllocationRepository.countByStatus(Status.REJECTED));
        customaryAllocationApplication.setTotalPending((int) customaryAllocationRepository.countByStatus(Status.PENDING));
        customaryAllocationApplication.setTotalReviewed((int) customaryAllocationRepository.countByStatus(Status.REVIEWED));
        customaryAllocationApplication.setTotalAppliedRequest(Math.toIntExact(customaryAllocationRepository.count()));
        long totalRegistered = customaryAllocationRepository.findByCreatedByOrderByCreatedAtDesc(user).size();
//        customaryAllocationApplication.setTotalRegisteredBusiness(Math.toIntExact(totalRegistered));

        return customaryAllocationApplication;
    }

    @Override
    @Transactional
    public void uploadFilesCustomary(Long id,
                                    MultipartFile passportPhoto,
                                    MultipartFile taxClearance,
                                    MultipartFile affidavit,
                                    MultipartFile communityConsentLetter,
                                    MultipartFile developmentSketch
                            ) throws IOException {
        CustomaryAllocationApplication entity = customaryAllocationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Form id not found"));
        if (!SecurityUtils.canViewAllApplications() && (entity.getCreatedBy() == null
                || !SecurityUtils.getCurrentUserEmail().equalsIgnoreCase(entity.getCreatedBy().getEmail()))) {
            throw new org.springframework.security.access.AccessDeniedException("You can only add files to your own application");
        }

        Map<String, MultipartFile> files = new LinkedHashMap<>();
        files.put("passportPhoto", passportPhoto);
        files.put("taxClearance", taxClearance);
        files.put("affidavit", affidavit);
        files.put("communityConsentLetter", communityConsentLetter);
        files.put("developmentSketch", developmentSketch);
        for (CheckedDocument document : checkCustomaryFiles(files)) {
            landDocuments.storeCustomary(entity, document.field(), document.file(), document.checked());
        }
        customaryAllocationRepository.save(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public LandDocument getCustomaryDocument(Long formId, String fieldName) {
        CustomaryAllocationApplication entity = customaryAllocationRepository.findById(formId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));
        return landDocuments.customaryDocument(entity, fieldName);
    }

    private record CheckedDocument(String sentAs, LandDocumentService.CustomaryField field, MultipartFile file,
                                   LandDocumentService.Checked checked) {
    }

    /**
     * The customary documents in a request, each checked. Empty parts are skipped; "data" is the application form
     * (a browser may send it as a file named "blob"); any other unknown part is refused.
     */
    private List<CheckedDocument> checkCustomaryFiles(Map<String, MultipartFile> files) {
        List<CheckedDocument> checked = new ArrayList<>();
        if (files == null) {
            return checked;
        }
        Set<String> seen = new HashSet<>();
        for (Map.Entry<String, MultipartFile> entry : files.entrySet()) {
            String name = entry.getKey();
            MultipartFile file = entry.getValue();
            if ("data".equals(name) || file == null || file.isEmpty()) {
                continue;
            }
            LandDocumentService.CustomaryField field = LandDocumentService.customaryField(name)
                    .orElseThrow(() -> LandDocumentService.unknownCustomaryField(name));
            if (!seen.add(field.name())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, field.label() + " was sent twice.");
            }
            checked.add(new CheckedDocument(name, field, file, landDocuments.check(field, file)));
        }
        return checked;
    }

    @Override
    public void uploadFilesStatutory(Long formId, MultipartFile passportPhoto, MultipartFile taxClearance, MultipartFile feeReceipt, MultipartFile ageDeclaration, MultipartFile naturalizationDoc, MultipartFile oathDeclaration) throws IOException {
        StatutoryAllocationApplication entity = statutoryApplicationRepository.findById(formId)
                .orElseThrow(() -> new NoSuchElementException("Form id not found"));

        if (passportPhoto != null && !passportPhoto.isEmpty()) {
            String path = storageService.store(passportPhoto, formId, "passportPhoto");
            entity.setPassportPhotos(path);
        }
        if (taxClearance != null && !taxClearance.isEmpty()) {
            entity.setTaxClearances(storageService.store(taxClearance, formId, "taxClearance"));
        }
        if (feeReceipt != null && !feeReceipt.isEmpty()) {
            entity.setFeeReceipt(storageService.store(feeReceipt, formId, "feeReceipt"));
        }
        if (ageDeclaration != null && !ageDeclaration.isEmpty()) {
            entity.setDeclarationOfAge(storageService.store(ageDeclaration, formId, "ageDeclaration"));
        }
        if (naturalizationDoc != null && !naturalizationDoc.isEmpty()) {
            entity.setNaturalizationDoc(storageService.store(naturalizationDoc, formId, "naturalizationDoc"));
        }
        if (oathDeclaration != null && !oathDeclaration.isEmpty()) {
            entity.setOathDeclaration(storageService.store(oathDeclaration, formId, "oathDeclaration"));
        }

        statutoryApplicationRepository.save(entity);
    }


    @Override
    @Transactional
    public LandSubmissionResponse saveFormRequest(CustomaryAllocationRequest formRequest) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(formRequest);
        CustomaryAllocationApplication entity = new CustomaryAllocationApplication();
        entity.setApplicationDate(LocalDate.now());
        entity.setStatus(Status.PENDING);
        entity.setPurposeDetail(formRequest.getPurposeDetail());
        entity.setLga(formRequest.getLga());
        entity.setNationality(formRequest.getNationality());
        entity.setApplicantTitle(formRequest.getApplicantTitle());
        entity.setStateOfOrigin(formRequest.getStateOfOrigin());
        entity.setEmail(formRequest.getEmail());
        entity.setMaritalStatus(formRequest.getMaritalStatus());
        entity.setNationality(formRequest.getNationality());
        entity.setStateOfOrigin(formRequest.getStateOfOrigin());
        entity.setEmail(formRequest.getEmail());
        entity.setFirstName(formRequest.getFirstName());
        entity.setLastName(formRequest.getLastName());
        entity.setIsPayed(false);
        entity.setGender(formRequest.getGender());
        entity.setTownOrArea(formRequest.getTownOrArea());
        entity.setCreatedAt(LocalDateTime.now());
        entity.setProposedBuildingType(formRequest.getProposedBuildingType());
        entity.setProposedDevelopmentCost(formRequest.getProposedDevelopmentCost());
        entity.setLandPurpose(formRequest.getLandPurpose());
        entity.setOccupation(formRequest.getOccupation());
        entity.setTownOrArea(formRequest.getTownOrArea());
        entity.setHomeAddress(formRequest.getHomeAddress());
        entity.setExistingLandLocation(formRequest.getExistingLandLocation());
        entity.setCommunityLeaderTitle(formRequest.getCommunityLeaderTitle());
        entity.setCreatedBy(getCurrentUser());
        entity = customaryAllocationRepository.save(entity);

        return new LandSubmissionResponse(entity.getId(), Map.of(), openCustomary(entity, declaration));
    }

    @Override
    @Transactional
    public LandSubmissionResponse saveStatutoryFormRequest(StatutoryApplicationRequest formRequest) {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept(formRequest);
        StatutoryAllocationApplication entity = new StatutoryAllocationApplication();
        entity.setApplicationNo(formRequest.getApplicationNo());
        entity.setStatus(Status.PENDING);
        entity.setFirstName(formRequest.getFirstName());
        entity.setLastName(formRequest.getLastName());
        entity.setAssignedDate(LocalDate.now());
        entity.setApplicationDate(LocalDate.now());
        entity.setGpsAccuracy(formRequest.getGpsAccuracy());
        entity.setLatitude(formRequest.getLatitude());
        entity.setLongitude(formRequest.getLongitude());
        entity.setAltitude(formRequest.getAltitude());
        entity.setIsAssignorOrAssignee(formRequest.getIsAssignorOrAssignee());
        entity.setApplicationFeeAmount(formRequest.getApplicationFeeAmount());
        entity.setOtherFeesBreakdown(formRequest.getOtherFeesBreakdown());
        entity.setGender(formRequest.getGender());
        entity.setHomeAddress(formRequest.getHomeAddress());
        entity.setLga(formRequest.getLga());
        entity.setNationality(formRequest.getNationality());
        entity.setOccupation(formRequest.getOccupation());
        entity.setTownOrArea(formRequest.getTownOrArea());
        entity.setTitle(formRequest.getTitle());
        entity.setLuacNo(formRequest.getLuacNo());
        entity.setOwnsStateLand(formRequest.getOwnsStateLand());
        entity.setIsLandDeveloped(formRequest.getIsLandDeveloped());
        entity.setStateOfOrigin(formRequest.getStateOfOrigin());
        entity.setEmail(formRequest.getEmail());
        entity.setMaritalStatus(formRequest.getMaritalStatus());
        entity.setPhoneNumber(formRequest.getPhoneNumber());
        entity.setSwornDeclaration(formRequest.getSwornDeclaration());
        entity.setResidentialBuildingType(formRequest.getResidentialBuildingType());
        entity.setPlotType(formRequest.getPlotType());
        entity.setApplicationFeeType(formRequest.getApplicationFeeType());
        entity.setPreviousAcquisitionDate(formRequest.getPreviousAcquisitionDate());
        entity.setAssigneeNameAndAddress(formRequest.getAssigneeNameAndAddress());
        entity.setAssignedDate(LocalDate.now());
        entity.setIsPayed(false);
        entity.setPlaceOfBirth(formRequest.getPlaceOfBirth());
        entity = statutoryApplicationRepository.save(entity);

        return new LandSubmissionResponse(entity.getId(), Map.of(), openStatutory(entity, declaration));
    }

    private ApplicationPaymentInfo openCustomary(CustomaryAllocationApplication entity, ApplicationDeclaration declaration) {
        Inspection inspection = new Inspection();
        inspection.setSourceService("CUSTOMARY LAND ALLOCATION");
        inspection.setApplicantName(entity.getFirstName() + " " + entity.getLastName());
        inspection.setApplicationType(entity.getLandPurpose());
        inspection.setCustomaryAllocationApplication(entity);
        return workflowService.open(ServiceType.LANDS_CUSTOMARY, entity.getId(), getCurrentUser(), inspection, entity.getEmail(), declaration);
    }

    private ApplicationPaymentInfo openStatutory(StatutoryAllocationApplication entity, ApplicationDeclaration declaration) {
        Inspection inspection = new Inspection();
        inspection.setSourceService("STATUTORY LAND ALLOCATION");
        inspection.setApplicantName(entity.getFirstName() + " " + entity.getLastName());
        inspection.setApplicationType(entity.getApplicationFeeType());
        inspection.setStatutoryAllocationApplication(entity);
        return workflowService.open(ServiceType.LANDS_STATUTORY, entity.getId(), getCurrentUser(), inspection, entity.getEmail(), declaration);
    }

    private LandApplicationResponse mapToResponse(LandApplication app) {
        return LandApplicationResponse.builder()
                .id(app.getId())
                .applicantEmail(app.getApplicantEmail())
                .approvalDate(app.getApprovalDate())
                .administrativeCharges(app.getAdministrativeCharges())
                .applicationDate(app.getApplicationDate())
                .certificateUrl(app.getCertificateUrl())
                .applicationType(app.getApplicationType())
                .status(app.getStatus())
                .districtHeadLetter(app.getDistrictHeadLetter())
                .documents(app.getDocuments())
                .processingFees(app.getProcessingFees())
                .declarationOfAge(app.getDeclarationOfAge())
                .localGovernmentConfirmationLetter(app.getLocalGovernmentConfirmationLetter())
                .taxClearances(app.getTaxClearances())
                .certificateUrl(app.getCertificateUrl())
                .build();
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
