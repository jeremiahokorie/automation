package com.automation.core.inspection.service.review;

import com.automation.core.lands.model.StatutoryAllocationApplication;
import com.automation.core.lands.repository.StatutoryApplicationRepository;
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

/**
 * Statutory land allocation. Its documents are stored as a path or URL on the record; only files inside the upload
 * directory can be opened.
 */
@Component
@RequiredArgsConstructor
public class StatutoryLandReviewMapper implements ApplicationReviewMapper<StatutoryAllocationApplication> {

    private record Doc(String id, String label, Function<StatutoryAllocationApplication, String> stored) {
    }

    private static final List<Doc> DOCUMENTS = List.of(
            new Doc("passportPhotos", "Passport photographs", StatutoryAllocationApplication::getPassportPhotos),
            new Doc("taxClearances", "Tax clearances", StatutoryAllocationApplication::getTaxClearances),
            new Doc("declarationOfAge", "Declaration of age", StatutoryAllocationApplication::getDeclarationOfAge),
            new Doc("administrativeCharges", "Administrative charges", StatutoryAllocationApplication::getAdministrativeCharges),
            new Doc("feeReceipt", "Fee receipt", StatutoryAllocationApplication::getFeeReceipt),
            new Doc("naturalizationDoc", "Naturalisation document", StatutoryAllocationApplication::getNaturalizationDoc),
            new Doc("oathDeclaration", "Oath declaration", StatutoryAllocationApplication::getOathDeclaration),
            new Doc("incorporationCertificate", "Certificate of incorporation", StatutoryAllocationApplication::getIncorporationCertificatePath),
            new Doc("memorandumArticles", "Memorandum and articles of association", StatutoryAllocationApplication::getMemorandumArticlesPath),
            new Doc("directorPhoto", "Director's photograph", StatutoryAllocationApplication::getDirectorPhotoPath),
            new Doc("corpTaxClearance1", "Company tax clearance (1)", StatutoryAllocationApplication::getCorpTaxClearance1Path),
            new Doc("corpTaxClearance2", "Company tax clearance (2)", StatutoryAllocationApplication::getCorpTaxClearance2Path),
            new Doc("corpTaxClearance3", "Company tax clearance (3)", StatutoryAllocationApplication::getCorpTaxClearance3Path),
            new Doc("regDoc1", "Registration document (1)", StatutoryAllocationApplication::getRegDoc1Path),
            new Doc("regDoc2", "Registration document (2)", StatutoryAllocationApplication::getRegDoc2Path),
            new Doc("regDoc3", "Registration document (3)", StatutoryAllocationApplication::getRegDoc3Path),
            new Doc("otherDoc1", "Other document (1)", StatutoryAllocationApplication::getOtherDoc1Path),
            new Doc("otherDoc2", "Other document (2)", StatutoryAllocationApplication::getOtherDoc2Path),
            new Doc("otherDoc3", "Other document (3)", StatutoryAllocationApplication::getOtherDoc3Path),
            new Doc("otherDoc4", "Other document (4)", StatutoryAllocationApplication::getOtherDoc4Path));

    private final StatutoryApplicationRepository repository;
    private final StoredFileReader files;

    @Override public Set<ServiceType> serviceTypes() { return Set.of(ServiceType.LANDS_STATUTORY); }
    @Override public String label() { return ServiceType.LANDS_STATUTORY.getLabel(); }
    @Override public Optional<StatutoryAllocationApplication> linked(Inspection inspection) { return Optional.ofNullable(inspection.getStatutoryAllocationApplication()); }
    @Override public Optional<StatutoryAllocationApplication> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(StatutoryAllocationApplication a) {
        return new ReviewApplicant(fullName(a.getFirstName(), a.getLastName()), text(a.getEmail()), text(a.getPhoneNumber()));
    }

    @Override
    public List<ReviewSection> sections(StatutoryAllocationApplication a) {
        return List.of(
                section("Application",
                        field("Application number", a.getApplicationNo()),
                        field("LUAC number", a.getLuacNo()),
                        field("Application date", a.getApplicationDate()),
                        field("Application fee type", a.getApplicationFeeType()),
                        field("Application fee amount", a.getApplicationFeeAmount()),
                        field("Other fees", a.getOtherFeesBreakdown())),
                section("Personal details",
                        field("Title", a.getTitle()),
                        field("Other title", a.getTitleOther()),
                        field("First name", a.getFirstName()),
                        field("Last name", a.getLastName()),
                        field("Gender", a.getGender()),
                        field("Date of birth", a.getDateOfBirth()),
                        field("Place of birth", a.getPlaceOfBirth()),
                        field("Nationality", a.getNationality()),
                        field("Other nationality", a.getNationalityOther()),
                        field("State of origin", a.getStateOfOrigin()),
                        field("Marital status", a.getMaritalStatus()),
                        field("Occupation", a.getOccupation()),
                        field("Other occupation", a.getOccupationOther())),
                section("Contact",
                        field("Home address", a.getHomeAddress()),
                        field("Town or area", a.getTownOrArea()),
                        field("Local government area", a.getLga()),
                        field("Phone number", a.getPhoneNumber()),
                        field("Email", a.getEmail())),
                section("Existing state land",
                        field("Already owns state land", a.getOwnsStateLand()),
                        field("Existing title number", a.getExistingTitleNo()),
                        field("Location of existing land", a.getExistingLandLocation()),
                        field("Existing land developed", a.getIsLandDeveloped())),
                section("Assignment",
                        field("Assignor or assignee", a.getIsAssignorOrAssignee()),
                        field("Assigned title number", a.getAssignedTitleNo()),
                        field("Location of assigned land", a.getAssignedLandLocation()),
                        field("Date assigned", a.getAssignedDate()),
                        field("Assignee's name and address", a.getAssigneeNameAndAddress()),
                        field("Assigned land developed", a.getAssignedLandDeveloped())),
                section("Plot",
                        field("Plot type", a.getPlotType()),
                        field("Plot type in detail", a.getPlotTypeDetail()),
                        field("Residential building type", a.getResidentialBuildingType()),
                        field("Plot size", a.getPlotSize()),
                        field("Other plot size", a.getPlotSizeOther()),
                        field("Latitude", a.getLatitude()),
                        field("Longitude", a.getLongitude()),
                        field("Altitude", a.getAltitude()),
                        field("GPS accuracy", a.getGpsAccuracy())),
                section("Investment",
                        field("Proposed investment", a.getProposedInvestment()),
                        field("Investment financing", a.getInvestmentFinancing())),
                section("Previous government acquisition",
                        field("Land previously acquired by government", a.getPreviousGovtAcquisition()),
                        field("Location", a.getPreviousAcquisitionLocation()),
                        field("Size", a.getPreviousAcquisitionSize()),
                        field("Date", a.getPreviousAcquisitionDate()),
                        field("Acquiring authority", a.getAcquiringAuthority()),
                        field("Compensation status", a.getCompensationStatus()),
                        field("Compensation part payment", a.getCompensationPartPayment())),
                section("Declaration",
                        field("Sworn declaration", a.getSwornDeclaration()),
                        signature("Applicant's signature", a.getApplicantSignature()),
                        field("Declaration date", a.getDeclarationDate()),
                        field("Illiterate jurat attached", a.getIlliterateJuratAttached())));
    }

    @Override
    public List<ReviewDocument> documents(StatutoryAllocationApplication a) {
        return DOCUMENTS.stream().map(d -> files.describe(d.id(), d.label(), d.stored().apply(a))).toList();
    }

    @Override
    public DocumentFile open(StatutoryAllocationApplication a, String documentId) {
        Doc doc = documentField(DOCUMENTS, d -> d.id().equals(documentId));
        return files.read(doc.stored().apply(a));
    }
}
