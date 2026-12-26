package com.automation.core.inspection.service.review;

import com.automation.core.lands.enums.LandDocumentOwner;
import com.automation.core.lands.model.CustomaryAllocationApplication;
import com.automation.core.lands.model.LandDocument;
import com.automation.core.lands.model.LandDocumentInfo;
import com.automation.core.lands.repository.CustomaryAllocationRepository;
import com.automation.core.lands.repository.LandDocumentRepository;
import com.automation.core.lands.service.service.LandApplicationService;
import com.automation.core.lands.service.serviceImpl.LandDocumentService;
import com.automation.core.inspection.dto.response.ReviewApplicant;
import com.automation.core.inspection.dto.response.ReviewDocument;
import com.automation.core.inspection.dto.response.ReviewSection;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.tracking.enums.ServiceType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.automation.core.inspection.service.review.ReviewFields.*;

/** Customary land allocation. Its documents are stored in the database (land_document). */
@Component
@RequiredArgsConstructor
public class CustomaryLandReviewMapper implements ApplicationReviewMapper<CustomaryAllocationApplication> {

    /** The URL the application keeps for each document once it is stored, by document id. */
    private static final Map<String, Function<CustomaryAllocationApplication, String>> STORED = Map.of(
            "passportPhoto", CustomaryAllocationApplication::getPassportPhoto,
            "taxClearance", CustomaryAllocationApplication::getTaxClearance,
            "affidavit", CustomaryAllocationApplication::getAffidavit,
            "communityConsentLetter", CustomaryAllocationApplication::getCommunityConsentLetter,
            "developmentSketch", CustomaryAllocationApplication::getDevelopmentSketch);

    private final CustomaryAllocationRepository repository;
    private final LandDocumentRepository documents;
    private final LandApplicationService landApplications;

    @Override public Set<ServiceType> serviceTypes() { return Set.of(ServiceType.LANDS_CUSTOMARY); }
    @Override public String label() { return ServiceType.LANDS_CUSTOMARY.getLabel(); }
    @Override public Optional<CustomaryAllocationApplication> linked(Inspection inspection) { return Optional.ofNullable(inspection.getCustomaryAllocationApplication()); }
    @Override public Optional<CustomaryAllocationApplication> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(CustomaryAllocationApplication a) {
        return new ReviewApplicant(fullName(a.getFirstName(), a.getLastName()), text(a.getEmail()), text(a.getPhoneNumber()));
    }

    @Override
    public List<ReviewSection> sections(CustomaryAllocationApplication a) {
        return List.of(
                section("Personal details",
                        field("Title", a.getApplicantTitle()),
                        field("First name", a.getFirstName()),
                        field("Last name", a.getLastName()),
                        field("Gender", a.getGender()),
                        field("Date of birth", a.getDateOfBirth()),
                        field("Place of birth", a.getPlaceOfBirth()),
                        field("Nationality", a.getNationality()),
                        field("State of origin", a.getStateOfOrigin()),
                        field("Marital status", a.getMaritalStatus()),
                        field("Occupation", a.getOccupation())),
                section("Contact",
                        field("Home address", a.getHomeAddress()),
                        field("Town or area", a.getTownOrArea()),
                        field("Local government area", a.getLga()),
                        field("Phone number", a.getPhoneNumber()),
                        field("Email", a.getEmail())),
                section("Land",
                        field("Already owns customary land", a.getOwnsCustomaryLand()),
                        field("Location of existing land", a.getExistingLandLocation()),
                        field("Purpose of the land", a.getLandPurpose()),
                        field("Purpose in detail", a.getPurposeDetail()),
                        field("Proposed building type", a.getProposedBuildingType()),
                        field("Plot size", a.getPlotSize()),
                        field("Other plot size", a.getPlotSizeOther()),
                        field("Latitude", a.getLatitude()),
                        field("Longitude", a.getLongitude()),
                        field("Altitude", a.getAltitude()),
                        field("GPS accuracy", a.getGpsAccuracy())),
                section("Development and fees",
                        field("Proposed development cost", a.getProposedDevelopmentCost()),
                        field("Development financing plan", a.getDevelopmentFinancingPlan()),
                        field("Application fee amount", a.getApplicationFeeAmount())),
                section("Community consent",
                        field("Community consent given", a.getCommunityConsent()),
                        field("Date of consent", a.getCommunityConsentDate()),
                        field("Community leader's name", a.getCommunityLeaderName()),
                        field("Community leader's title", a.getCommunityLeaderTitle())),
                section("Declaration",
                        signature("Signature or mark", a.getSignatureOrMark()),
                        field("Declaration date", a.getDeclarationDate()),
                        field("Application date", a.getApplicationDate())));
    }

    @Override
    public List<ReviewDocument> documents(CustomaryAllocationApplication a) {
        Map<String, LandDocumentInfo> stored = a.getId() == null ? Map.of()
                : documents.findInfo(LandDocumentOwner.CUSTOMARY, a.getId()).stream()
                .collect(Collectors.toMap(LandDocumentInfo::fieldName, d -> d, (x, y) -> x));
        return LandDocumentService.CUSTOMARY_FIELDS.stream().map(field -> {
            LandDocumentInfo info = stored.get(field.name());
            return info == null ? ReviewDocument.unavailable(field.name(), field.label())
                    : new ReviewDocument(field.name(), field.label(), info.fileName(), info.contentType(), info.size(), true);
        }).toList();
    }

    @Override
    public DocumentFile open(CustomaryAllocationApplication a, String documentId) {
        Function<CustomaryAllocationApplication, String> url = STORED.get(documentId);
        if (url == null) {
            throw notUploaded();
        }
        boolean stored = documents.findInfo(LandDocumentOwner.CUSTOMARY, a.getId()).stream()
                .anyMatch(d -> d.fieldName().equals(documentId));
        if (!stored) {
            // The application keeps a document's URL once it is stored, so a URL without content is a lost file
            throw url.apply(a) == null || url.apply(a).isBlank() ? notUploaded() : missing();
        }
        LandDocument document = landApplications.getCustomaryDocument(a.getId(), documentId);
        return new DocumentFile(document.getFileName() != null ? document.getFileName() : document.getFieldName(),
                document.getContentType(), document.getContent());
    }
}
