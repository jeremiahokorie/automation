package com.automation.core.lands.controller;

import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.lands.dto.response.LandUploadReviewResponse;
import com.automation.core.lands.service.review.LandUploadReviewService;
import com.automation.util.SecurityUtils;
import com.automation.util.constant.AppConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Staff review of the land uploads that have no inspection. Each needs both its own read permission and INSP_R:
 * citizens hold the read permissions too, so the read permission alone would show them other people's uploads.
 */
@RestController
@RequestMapping("/api/lands")
@RequiredArgsConstructor
public class LandUploadReviewController {

    static final String CAN_REVIEW_COFO = SecurityUtils.CAN_VIEW_ALL_APPLICATIONS + " and hasAnyAuthority('ROLE_SUPERADMIN', 'COO_R')";
    static final String CAN_REVIEW_GROUND_RENT = SecurityUtils.CAN_VIEW_ALL_APPLICATIONS + " and hasAnyAuthority('ROLE_SUPERADMIN', 'GR_R')";
    static final String CAN_REVIEW_STATUTORY = SecurityUtils.CAN_VIEW_ALL_APPLICATIONS + " and hasAnyAuthority('ROLE_SUPERADMIN', 'STAT_ALLOC_R')";

    private final LandUploadReviewService reviewService;

    @GetMapping("/certificate-of-occupancy/{id}/review")
    @PreAuthorize(CAN_REVIEW_COFO)
    public ResponseEntity<AppResponse<LandUploadReviewResponse>> certificateOfOccupancy(@PathVariable Long id) {
        return ok(reviewService.certificateOfOccupancy(id));
    }

    @GetMapping("/certificate-of-occupancy/{id}/documents/{documentId}")
    @PreAuthorize(CAN_REVIEW_COFO)
    public ResponseEntity<byte[]> certificateOfOccupancyDocument(@PathVariable Long id, @PathVariable String documentId) {
        return reviewService.certificateOfOccupancyDocument(id, documentId).inline(documentId);
    }

    @GetMapping("/ground-rent/{id}/review")
    @PreAuthorize(CAN_REVIEW_GROUND_RENT)
    public ResponseEntity<AppResponse<LandUploadReviewResponse>> groundRent(@PathVariable Long id) {
        return ok(reviewService.groundRent(id));
    }

    @GetMapping("/ground-rent/{id}/documents/{documentId}")
    @PreAuthorize(CAN_REVIEW_GROUND_RENT)
    public ResponseEntity<byte[]> groundRentDocument(@PathVariable Long id, @PathVariable String documentId) {
        return reviewService.groundRentDocument(id, documentId).inline(documentId);
    }

    @GetMapping("/statutory-allocation/{id}/review")
    @PreAuthorize(CAN_REVIEW_STATUTORY)
    public ResponseEntity<AppResponse<LandUploadReviewResponse>> statutoryAllocation(@PathVariable Long id) {
        return ok(reviewService.statutoryAllocation(id));
    }

    @GetMapping("/statutory-allocation/{id}/documents/{documentId}")
    @PreAuthorize(CAN_REVIEW_STATUTORY)
    public ResponseEntity<byte[]> statutoryAllocationDocument(@PathVariable Long id, @PathVariable String documentId) {
        return reviewService.statutoryAllocationDocument(id, documentId).inline(documentId);
    }

    private static ResponseEntity<AppResponse<LandUploadReviewResponse>> ok(LandUploadReviewResponse review) {
        return ResponseEntity.ok(AppResponse.<LandUploadReviewResponse>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                .status(HttpStatus.OK.value()).data(review).error("").build());
    }
}
