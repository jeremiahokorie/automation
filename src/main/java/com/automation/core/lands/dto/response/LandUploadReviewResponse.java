package com.automation.core.lands.dto.response;

import com.automation.core.inspection.dto.response.ReviewApplicant;
import com.automation.core.inspection.dto.response.ReviewDocument;
import com.automation.core.inspection.dto.response.ReviewSection;
import com.automation.util.enums.Status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Everything a Certificate of Occupancy, ground rent or statutory allocation upload contains, for the staff member
 * reviewing it. These forms have no inspection or tracking record, so the decision fields come from the record.
 * {@code type} is CERTIFICATE_OF_OCCUPANCY, GROUND_RENT or STATUTORY_ALLOCATION.
 */
public record LandUploadReviewResponse(Long id, String type, String serviceLabel, Status status,
                                       LocalDateTime createdAt, String comment, LocalDate approvalDate,
                                       LocalDate rejectionDate, String description,
                                       LocalDateTime declarationAcceptedAt, String declarationVersion,
                                       ReviewApplicant applicant, List<ReviewSection> sections,
                                       List<ReviewDocument> documents) {
}
