package com.automation.core.inspection.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.inspection.dto.response.ApplicationReviewResponse;
import com.automation.core.inspection.dto.response.InspectionResponse;
import com.automation.core.inspection.dto.response.ReviewApplicant;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.review.ApplicationReviewMapper;
import com.automation.core.inspection.service.review.DocumentFile;
import com.automation.core.inspection.service.review.ReviewFields;
import com.automation.core.tracking.dto.response.TrackingHistoryResponse;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.repository.ApplicationTrackingHistoryRepository;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Everything an application contains, for the officer or admin reviewing it: its fields, its documents and its
 * history. Each application type is shown by its {@link ApplicationReviewMapper}; a type with none shows no
 * sections or documents.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApplicationReviewService {

    private final InspectionRepository inspectionRepository;
    private final ApplicationTrackingRepository trackingRepository;
    private final ApplicationTrackingHistoryRepository historyRepository;
    private final List<ApplicationReviewMapper<?>> mappers;

    /** An application record together with the mapper that shows it. */
    private record Found<T>(ApplicationReviewMapper<T> mapper, T record) {
    }

    @Transactional(readOnly = true)
    public ApplicationReviewResponse review(Long inspectionId) {
        Inspection inspection = inspectionRepository.findById(inspectionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Application not found"));
        Optional<ApplicationTracking> tracking = tracking(inspection);
        Optional<Found<?>> found = find(inspection, tracking);

        List<TrackingHistoryResponse> history = tracking
                .map(t -> historyRepository.findByTrackingIdOrderByCreatedAtAsc(t.getId()).stream()
                        .map(TrackingHistoryResponse::from).toList())
                .orElse(List.of());
        return found.map(f -> build(inspection, tracking, f, history))
                .orElseGet(() -> new ApplicationReviewResponse(InspectionResponse.from(inspection),
                        serviceLabel(inspection, tracking, null), applicant(inspection, tracking, null),
                        List.of(), List.of(), history));
    }

    @Transactional(readOnly = true)
    public DocumentFile document(Long inspectionId, String documentId) {
        Inspection inspection = inspectionRepository.findById(inspectionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Application not found"));
        Found<?> found = find(inspection, tracking(inspection)).orElseThrow(ReviewFields::notUploaded);
        return open(found, documentId);
    }

    private <T> ApplicationReviewResponse build(Inspection inspection, Optional<ApplicationTracking> tracking, Found<T> found,
                                                List<TrackingHistoryResponse> history) {
        return new ApplicationReviewResponse(InspectionResponse.from(inspection),
                serviceLabel(inspection, tracking, found.mapper()),
                applicant(inspection, tracking, found.mapper().applicant(found.record())),
                found.mapper().sections(found.record()), found.mapper().documents(found.record()), history);
    }

    private static <T> DocumentFile open(Found<T> found, String documentId) {
        return found.mapper().open(found.record(), documentId);
    }

    private Optional<ApplicationTracking> tracking(Inspection inspection) {
        return inspection.getTrackingReference() == null ? Optional.empty()
                : trackingRepository.findByTrackingReference(inspection.getTrackingReference());
    }

    /** The record the inspection links to; otherwise the one its tracking record names. */
    private Optional<Found<?>> find(Inspection inspection, Optional<ApplicationTracking> tracking) {
        for (ApplicationReviewMapper<?> mapper : mappers) {
            Optional<Found<?>> linked = linked(mapper, inspection);
            if (linked.isPresent()) {
                return linked;
            }
        }
        return tracking.filter(t -> ServiceType.isKnown(t.getServiceId()) && t.getApplicationId() != null)
                .flatMap(t -> mappers.stream()
                        .filter(m -> m.serviceTypes().contains(ServiceType.valueOf(t.getServiceId())))
                        .findFirst()
                        .flatMap(m -> byId(m, t.getApplicationId())));
    }

    private static <T> Optional<Found<?>> linked(ApplicationReviewMapper<T> mapper, Inspection inspection) {
        return mapper.linked(inspection).map(record -> new Found<>(mapper, record));
    }

    private static <T> Optional<Found<?>> byId(ApplicationReviewMapper<T> mapper, Long id) {
        return mapper.find(id).map(record -> new Found<>(mapper, record));
    }

    private static String serviceLabel(Inspection inspection, Optional<ApplicationTracking> tracking, ApplicationReviewMapper<?> mapper) {
        return tracking.map(ApplicationTracking::getServiceId).filter(ServiceType::isKnown)
                .map(id -> ServiceType.valueOf(id).getLabel())
                .orElse(mapper != null ? mapper.label() : inspection.getSourceService());
    }

    /** From the tracking record's user when there is one; otherwise as the application records them. */
    private static ReviewApplicant applicant(Inspection inspection, Optional<ApplicationTracking> tracking, ReviewApplicant fromRecord) {
        Optional<User> user = tracking.map(ApplicationTracking::getUser);
        if (user.isPresent()) {
            User u = user.get();
            String name = ReviewFields.fullName(u.getFirstName(), u.getLastName());
            return new ReviewApplicant(name, u.getEmail(), u.getPhoneNumber());
        }
        if (fromRecord != null) {
            return fromRecord;
        }
        return new ReviewApplicant(inspection.getApplicantName(), null, null);
    }
}
