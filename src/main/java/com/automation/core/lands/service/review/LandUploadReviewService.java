package com.automation.core.lands.service.review;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.global.exception.ApiException;
import com.automation.core.inspection.dto.response.ReviewApplicant;
import com.automation.core.inspection.dto.response.ReviewDocument;
import com.automation.core.inspection.dto.response.ReviewSection;
import com.automation.core.inspection.service.review.DocumentFile;
import com.automation.core.inspection.service.review.StoredFileReader;
import com.automation.core.lands.dto.response.LandUploadReviewResponse;
import com.automation.core.lands.model.CertificateOfOccupancy;
import com.automation.core.lands.model.GroundRent;
import com.automation.core.lands.model.StatutoryAllocation;
import com.automation.core.lands.repository.CertificateOfOccupancyRepository;
import com.automation.core.lands.repository.GroundRentRepository;
import com.automation.core.lands.repository.StatutoryAllocationRepository;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;

import static com.automation.core.inspection.service.review.ReviewFields.*;

/**
 * The review of the three land uploads that have no inspection: Certificate of Occupancy, ground rent and the
 * document-upload statutory allocation. Their documents are stored as disk paths and are read only through
 * {@link StoredFileReader}. Like the application review, it never shows a file path.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LandUploadReviewService {

    public static final String NOT_FOUND = "Application not found";

    private record Doc<T>(String id, String label, Function<T, String> stored) {
    }

    private static final List<Doc<CertificateOfOccupancy>> COFO_DOCUMENTS = List.of(
            new Doc<>("districtHeadLetter", "District head's letter", CertificateOfOccupancy::getDistrictHeadLetter),
            new Doc<>("salesAgreement", "Sales agreement", CertificateOfOccupancy::getSalesAgreement),
            new Doc<>("declarationOfAge", "Declaration of age", CertificateOfOccupancy::getDeclarationOfAge),
            new Doc<>("taxClearance", "Tax clearance", CertificateOfOccupancy::getTaxClearance),
            new Doc<>("surveyData", "Survey data", CertificateOfOccupancy::getSurveyData),
            new Doc<>("localGovernmentConfirmationLetter", "Local government confirmation letter",
                    CertificateOfOccupancy::getLocalGovernmentConfirmationLetter));

    private static final List<Doc<GroundRent>> GROUND_RENT_DOCUMENTS = List.of(
            new Doc<>("file", "Supporting document", GroundRent::getOptionalFile));

    private static final List<Doc<StatutoryAllocation>> STATUTORY_DOCUMENTS = List.of(
            new Doc<>("passportPhotos", "Passport photographs", StatutoryAllocation::getPassportPhotos),
            new Doc<>("taxClearances", "Tax clearances", StatutoryAllocation::getTaxClearances),
            new Doc<>("declarationOfAge", "Declaration of age", StatutoryAllocation::getDeclarationOfAge),
            new Doc<>("administrativeCharges", "Administrative charges", StatutoryAllocation::getAdministrativeCharges),
            new Doc<>("processingFees", "Processing fees", StatutoryAllocation::getProcessingFees));

    private final CertificateOfOccupancyRepository certificates;
    private final GroundRentRepository groundRents;
    private final StatutoryAllocationRepository statutoryAllocations;
    private final StoredFileReader files;

    public LandUploadReviewResponse certificateOfOccupancy(Long id) {
        CertificateOfOccupancy c = find(certificates, id);
        return response(c.getId(), "CERTIFICATE_OF_OCCUPANCY", "Certificate of Occupancy", c.getStatus(),
                c.getCreatedAt(), c.getComment(), c.getApprovalDate(), c.getRejectionDate(), c.getDeclaration(),
                new ReviewApplicant(text(c.getApplicantName()), text(c.getApplicantEmail()), null),
                List.of(section("Applicant",
                                field("Applicant name", c.getApplicantName()),
                                field("Email", c.getApplicantEmail())),
                        section("Certificate",
                                field("Certificate issued", c.getCertificateUrl() != null && !c.getCertificateUrl().isBlank()))),
                documents(COFO_DOCUMENTS, c));
    }

    public DocumentFile certificateOfOccupancyDocument(Long id, String documentId) {
        return open(COFO_DOCUMENTS, find(certificates, id), documentId);
    }

    public LandUploadReviewResponse groundRent(Long id) {
        GroundRent g = find(groundRents, id);
        return response(g.getId(), "GROUND_RENT", "Ground rent", g.getStatus(), g.getCreatedAt(), g.getComment(),
                g.getApprovalDate(), g.getRejectionDate(), g.getDeclaration(),
                // The ground rent form records no applicant.
                new ReviewApplicant(null, null, null),
                List.of(section("Land",
                        field("BA number", g.getBaNo()),
                        field("Land number", g.getLandNo()),
                        field("Record", g.getRecord()),
                        field("Rent", g.getRent()))),
                documents(GROUND_RENT_DOCUMENTS, g));
    }

    public DocumentFile groundRentDocument(Long id, String documentId) {
        return open(GROUND_RENT_DOCUMENTS, find(groundRents, id), documentId);
    }

    public LandUploadReviewResponse statutoryAllocation(Long id) {
        StatutoryAllocation s = find(statutoryAllocations, id);
        return response(s.getId(), "STATUTORY_ALLOCATION", "Statutory land allocation (document upload)",
                s.getStatus(), s.getCreatedAt(), s.getComment(), s.getApprovalDate(), s.getRejectionDate(),
                s.getDeclaration(),
                new ReviewApplicant(text(s.getApplicantName()), text(s.getApplicantEmail()), null),
                List.of(section("Applicant",
                        field("Applicant name", s.getApplicantName()),
                        field("Email", s.getApplicantEmail()))),
                documents(STATUTORY_DOCUMENTS, s));
    }

    public DocumentFile statutoryAllocationDocument(Long id, String documentId) {
        return open(STATUTORY_DOCUMENTS, find(statutoryAllocations, id), documentId);
    }

    private static <T> T find(JpaRepository<T, Long> repository, Long id) {
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    private <T> List<ReviewDocument> documents(List<Doc<T>> docs, T record) {
        return docs.stream().map(d -> files.describe(d.id(), d.label(), d.stored().apply(record))).toList();
    }

    private <T> DocumentFile open(List<Doc<T>> docs, T record, String documentId) {
        Doc<T> doc = documentField(docs, d -> d.id().equals(documentId));
        return files.read(doc.stored().apply(record));
    }

    private static LandUploadReviewResponse response(Long id, String type, String label, Status status,
                                                     LocalDateTime createdAt, String comment, LocalDate approvalDate,
                                                     LocalDate rejectionDate, ApplicationDeclaration declaration,
                                                     ReviewApplicant applicant, List<ReviewSection> sections,
                                                     List<ReviewDocument> documents) {
        return new LandUploadReviewResponse(id, type, label, status, createdAt, text(comment), approvalDate,
                rejectionDate,
                declaration == null ? null : text(declaration.getDescription()),
                declaration == null ? null : declaration.getAcceptedAt(),
                declaration == null ? null : declaration.getVersion(),
                applicant, sections, documents);
    }
}
