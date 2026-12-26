package com.automation.core.inspection.service.review;

import com.automation.core.inspection.dto.response.ReviewApplicant;
import com.automation.core.inspection.dto.response.ReviewDocument;
import com.automation.core.inspection.dto.response.ReviewSection;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.tracking.enums.ServiceType;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Shows one application type to the officer reviewing it: its submitted fields in form order, its document fields
 * and how to open them. One Spring bean per type; {@code ApplicationReviewService} picks the one that applies.
 * Leave out ids, foreign keys, file paths, payment references, internal flags and account details.
 */
public interface ApplicationReviewMapper<T> {

    /** The tracking service types this mapper shows, used to find the record when the inspection has no link. */
    Set<ServiceType> serviceTypes();

    /** Shown when the application has no tracking record to name its service. */
    String label();

    /** The application record the inspection links to, if it links to one of this type. */
    Optional<T> linked(Inspection inspection);

    /** The application record with this id, for inspections that have only a tracking record. */
    Optional<T> find(Long applicationId);

    /** The applicant as the application records them, used when there is no tracking record. */
    ReviewApplicant applicant(T record);

    List<ReviewSection> sections(T record);

    /** Every document field of the type, including empty ones. */
    default List<ReviewDocument> documents(T record) {
        return List.of();
    }

    /** The document's bytes; 404 "This document was not uploaded" or "The file for this document is missing". */
    default DocumentFile open(T record, String documentId) {
        throw ReviewFields.notUploaded();
    }
}
