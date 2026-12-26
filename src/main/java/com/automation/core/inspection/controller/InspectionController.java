package com.automation.core.inspection.controller;


import org.springframework.security.access.prepost.PreAuthorize;
import com.automation.util.SecurityUtils;
import com.automation.core.basepa.dto.response.EnvironmentResponse;
import com.automation.core.commerce.dto.request.ApprovalandRejectRequest;
import com.automation.core.commerce.dto.response.ApprovalandRejectResponse;
import com.automation.core.commerce.dto.response.BusinessRegistrationResponse;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.inspection.dto.request.InspectionRequest;
import com.automation.core.inspection.dto.request.OverrideRequest;
import com.automation.core.inspection.dto.request.StatusUpdateDto;
import com.automation.core.inspection.dto.response.ApplicationReviewResponse;
import com.automation.core.inspection.dto.response.PendingApprovalSummary;
import com.automation.core.inspection.service.ApplicationReviewService;
import com.automation.core.inspection.service.review.DocumentFile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import java.nio.charset.StandardCharsets;
import com.automation.config.OverrideDeniedHandler;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import com.automation.core.inspection.dto.response.InspectionResponse;
import com.automation.core.inspection.service.InspectionService.InspectionService;
import com.automation.util.constant.AppConstant;
import com.automation.util.enums.Status;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@Slf4j
@RequestMapping("/inspection")
@RequiredArgsConstructor
public class InspectionController {
    private final InspectionService inspectionService;
    private final ApplicationReviewService reviewService;


    @PreAuthorize("isAuthenticated()")
    @PostMapping("create-inspection")
    @ApiOperation(value = "create a new inspection request",
            notes = "This endpoint creates a new inspection request")
    public ResponseEntity<AppResponse<InspectionResponse>>createInspection(@RequestBody InspectionRequest inspectionRequest){
        InspectionResponse inspectionResponse = inspectionService.createInspection(inspectionRequest);
        AppResponse<InspectionResponse> appResponse = AppResponse.<InspectionResponse>builder()
                .message(AppConstant.ApiResponseMessage.CREATED)
                .status(HttpStatus.OK.value()).data(inspectionResponse).error("").build();
        return new ResponseEntity<>(appResponse, HttpStatus.OK);
    }

    @PreAuthorize(SecurityUtils.CAN_VIEW_ALL_APPLICATIONS)
    @GetMapping("/pending-inspection")
    @ApiOperation(value = "get all pending inspection requests",
            notes = "This endpoint returns all pending inspection requests")
    public ResponseEntity<AppResponse<List<InspectionResponse>>> getPendingInspection() {
       List<InspectionResponse> responses = inspectionService.getAllInspectionRequest();
       return ResponseEntity.ok().body(AppResponse.<List<InspectionResponse>>builder()
                       .message(AppConstant.ApiResponseMessage.GET)
                       .status(HttpStatus.OK.value()).data(responses).error("").build());
    }

    @PreAuthorize(SecurityUtils.CAN_VIEW_ALL_APPLICATIONS)
    @GetMapping("/paginated/inspection")
    @ApiOperation(value = "get all inspection requests with pagination",
            notes = "This endpoint returns all inspection requests with pagination")
    public ResponseEntity<AppResponse<Page<InspectionResponse>>> getPaginatedInspection(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        Page<InspectionResponse> pages = inspectionService.getPaginatedInspection(page, size, sortBy, sortDir);
        AppResponse<Page<InspectionResponse>> response = AppResponse.<Page<InspectionResponse>>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                .status(HttpStatus.OK.value())
                .data(pages)
                .build();
        return ResponseEntity.ok(response);
    }

    @PreAuthorize(SecurityUtils.CAN_VIEW_ALL_APPLICATIONS)
    @GetMapping("/paginated/inspection/{offset}/{pageSize}")
    @ApiOperation(value = "get all inspection requests with pagination",
            notes = "This endpoint returns all inspection requests with pagination")
    public ResponseEntity<AppResponse<Page<InspectionResponse>>>getPaginatedInspections(
            @PathVariable int offset,
            @PathVariable int pageSize) {
        int zeroBasedPage = offset > 0 ? offset - 1 : 0;
        Page<InspectionResponse> pages = inspectionService.getPaginatedInspections(zeroBasedPage, pageSize);
        AppResponse<Page<InspectionResponse>> response = AppResponse.<Page<InspectionResponse>>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                //.recordCount(pages.getSize())
                .status(HttpStatus.OK.value())
                .data(pages)
                .build();
        return ResponseEntity.ok(response);
    }

    @PreAuthorize(SecurityUtils.IS_OFFICER)
    @PutMapping("/{id}/status")
    @ApiOperation(value = "update inspection status",
            notes = "This endpoint updates the status of an inspection request")
    public ResponseEntity<AppResponse<InspectionResponse>> updateStatus(@PathVariable Long id, @RequestBody StatusUpdateDto dto) {
        InspectionResponse inspection = inspectionService.updateInspectionStatus(id,dto);
        AppResponse<InspectionResponse>response = AppResponse.<InspectionResponse>builder()
                .message(AppConstant.ApiResponseMessage.UPDATE)
                .status(HttpStatus.OK.value()).data(inspection).build();
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = OverrideDeniedHandler.class)
    @GetMapping("/pending-approval")
    @ApiOperation(value = "applications pending approval",
            notes = "Paid applications not yet decided, longest waiting first. waitingOn is OFFICER, SUPERADMIN or empty for both.")
    public ResponseEntity<AppResponse<Page<InspectionResponse>>> getPendingApproval(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String waitingOn) {
        Page<InspectionResponse> pages = inspectionService.getPendingApproval(page, size, waitingOn);
        return ResponseEntity.ok(AppResponse.<Page<InspectionResponse>>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                .status(HttpStatus.OK.value()).data(pages).error("").build());
    }

    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = OverrideDeniedHandler.class)
    @GetMapping("/pending-approval/summary")
    @ApiOperation(value = "how many applications are pending approval",
            notes = "The total, and how many are waiting on an officer and on a super admin")
    public ResponseEntity<AppResponse<PendingApprovalSummary>> getPendingApprovalSummary() {
        return ResponseEntity.ok(AppResponse.<PendingApprovalSummary>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                .status(HttpStatus.OK.value()).data(inspectionService.getPendingApprovalSummary()).error("").build());
    }

    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = OverrideDeniedHandler.class)
    @PostMapping("/{id}/override")
    @ApiOperation(value = "override a pending application",
            notes = "A global admin approves or rejects a paid, undecided application in one step, with a reason")
    public ResponseEntity<AppResponse<InspectionResponse>> override(@PathVariable Long id, @RequestBody OverrideRequest request) {
        InspectionResponse inspection = inspectionService.override(id, request);
        return ResponseEntity.ok(AppResponse.<InspectionResponse>builder()
                .message(AppConstant.ApiResponseMessage.UPDATE)
                .status(HttpStatus.OK.value()).data(inspection).build());
    }

    @PreAuthorize(SecurityUtils.CAN_VIEW_ALL_APPLICATIONS)
    @GetMapping("/{id}/review")
    @ApiOperation(value = "everything an application contains",
            notes = "Every submitted field, the documents and the history, for the officer or admin reviewing it")
    public ResponseEntity<AppResponse<ApplicationReviewResponse>> review(@PathVariable Long id) {
        return ResponseEntity.ok(AppResponse.<ApplicationReviewResponse>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                .status(HttpStatus.OK.value()).data(reviewService.review(id)).error("").build());
    }

    @PreAuthorize(SecurityUtils.CAN_VIEW_ALL_APPLICATIONS)
    @GetMapping("/{id}/documents/{documentId}")
    @ApiOperation(value = "open a document of an application", notes = "documentId is a document's id from the review")
    public ResponseEntity<byte[]> document(@PathVariable Long id, @PathVariable String documentId) {
        DocumentFile file = reviewService.document(id, documentId);
        String fileName = file.fileName() != null ? file.fileName() : documentId;
        String contentType = file.contentType() != null ? file.contentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(fileName, StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(file.content());
    }
}
