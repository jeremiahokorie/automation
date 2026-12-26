package com.automation.core.inspection.dto.response;

import com.automation.core.tracking.dto.response.TrackingHistoryResponse;

import java.util.List;

/** Everything an application contains, for the officer or admin reviewing it. */
public record ApplicationReviewResponse(InspectionResponse inspection, String serviceLabel, ReviewApplicant applicant,
                                        List<ReviewSection> sections, List<ReviewDocument> documents,
                                        List<TrackingHistoryResponse> history) {
}
