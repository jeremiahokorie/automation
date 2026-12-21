package com.automation.core.lands.controller;

import com.automation.core.lands.dto.response.LandSubmissionResponse;
import com.automation.core.basepa.dto.response.EnvironmentSummaryResponse;
import com.automation.core.commerce.dto.response.LandApplicationSummaryResponse;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.lands.dto.request.CustomaryAllocationRequest;
import com.automation.core.lands.dto.request.LandApplicationRequest;
import com.automation.core.lands.dto.request.StatutoryApplicationRequest;
import com.automation.core.lands.dto.response.CustomaryAllocationResponse;
import com.automation.core.lands.dto.response.LandApplicationResponse;
import com.automation.core.lands.dto.response.StatutoryAllocationResponse;
import com.automation.core.lands.dto.response.StatutoryApplicationResponse;
import com.automation.core.lands.service.service.LandApplicationService;
import com.automation.util.constant.AppConstant;
import io.swagger.annotations.ApiResponse;
import io.swagger.annotations.ApiResponses;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import com.automation.core.lands.model.LandDocument;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/land")
@RequiredArgsConstructor
public class LandApplicationController {
    private final LandApplicationService landApplicationService;


    @PostMapping(value = "/submit-customary", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'CUST_ALLOC_W')")
    @Operation(
            summary = "Submit customary land application with files",
            description = "Unified endpoint to submit customary application data and required documents in a single request. "
                    + "Send the form as a JSON part named data, and each document (PDF, JPG or PNG, 1 MB or smaller) as a part "
                    + "named passportPhoto, taxClearance, affidavit, communityConsentLetter or developmentSketch.")
    public ResponseEntity<?> submitCustomary(
            @RequestPart("data") CustomaryAllocationRequest request,
            // Every file part, keyed by its name: passportPhoto, taxClearance, affidavit, communityConsentLetter,
            // developmentSketch. (@RequestPart cannot bind a Map, so files sent that way never arrived.)
            @RequestParam Map<String, MultipartFile> files
    ) throws IOException {
        LandSubmissionResponse result = landApplicationService.submitCustomaryApplication(request, files);
        return ResponseEntity.ok(Map.of("message", "Application submitted successfully",
                "formId", result.formId(), "uploads", result.uploads(), "payment", result.payment()));
    }


    @PostMapping("/submit-customary-data")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'CUST_ALLOC_W')")
    @Operation(summary = "Create a new customary application endpoint.",
            description = " This endpoint will return the ID of the request after a successful creation, pass the ID when user is uploading the files from the /upload-customary-files endpoint, Creates a new customary request in the system with the provided information."
    )
    public ResponseEntity<?> submitForm(@RequestBody CustomaryAllocationRequest formRequest) {
        LandSubmissionResponse result = landApplicationService.saveFormRequest(formRequest);
        return ResponseEntity.ok(Map.of("formId", result.formId(), "payment", result.payment()));
    }

    @PostMapping(value = "/upload-customary-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'CUST_ALLOC_W')")
    @Operation(
            summary = "Endpoint to Upload Customary files alone",
            description = "Returns Files uploaded successfully.Pass the formId returned from the submit-customary-data response as formId in this request" +
                    " and upload files"
    )
    public ResponseEntity<?> uploadFiles(
            @RequestParam("formId") Long formId,
            @RequestPart(value = "passportPhoto", required = false) MultipartFile passportPhoto,
            @RequestPart(value = "taxClearance", required = false) MultipartFile taxClearance,
            @RequestPart(value = "affidavit", required = false) MultipartFile affidavit,
            @RequestPart(value = "communityConsentLetter", required = false) MultipartFile communityConsentLetter,
            @RequestPart(value = "developmentSketch", required = false) MultipartFile developmentSketch
    ) throws IOException {
        landApplicationService.uploadFilesCustomary(formId, passportPhoto, taxClearance, affidavit, communityConsentLetter, developmentSketch);
        return ResponseEntity.ok("Files uploaded successfully");
    }

    @GetMapping("/customary/{formId}/documents/{fieldName}")
    @Operation(summary = "Open a document of a customary land application",
            description = "For the applicant, and for staff who see everyone's applications. The URL is the one stored "
                    + "on the application (passportPhoto, taxClearance, ...).")
    public ResponseEntity<byte[]> getCustomaryDocument(@PathVariable Long formId, @PathVariable String fieldName) {
        LandDocument document = landApplicationService.getCustomaryDocument(formId, fieldName);
        String fileName = document.getFileName() != null ? document.getFileName() : document.getFieldName();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(fileName, StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(document.getContent());
    }

    @GetMapping("/all-customary-allocations")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'CUST_ALLOC_R')")
    @Operation(
            summary = "Get all created statutory application from the database",
            description = "This endpoint is for fetching all created statutory request from the database."
    )
    public ResponseEntity<AppResponse<List<CustomaryAllocationResponse>>> getAllCustomaryAllocations() {
        List<CustomaryAllocationResponse> allocations = landApplicationService.getAllCustomaryAllocations();
        return ResponseEntity.ok().body(AppResponse.<List<CustomaryAllocationResponse>>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                .status(HttpStatus.OK.value()).data(allocations).error("").build());
    }

    @GetMapping("/statutory-summary")
    @Operation(
            summary = "Get summary of the statutory application ",
            description = "This endpoint is for user to get  statutory summary."
    )
    public ResponseEntity<LandApplicationSummaryResponse>getAllsummary(){
        LandApplicationSummaryResponse landApp = landApplicationService.getAllStatutorySummary();
        return ResponseEntity.ok().body(landApp);
    }

    @GetMapping("/customary-summary")
    @Operation(
            summary = "Get summary of the customary application ",
            description = "This endpoint is for user to get  customary summary."
    )
    public ResponseEntity<LandApplicationSummaryResponse>summary(){
        LandApplicationSummaryResponse landApp = landApplicationService.getAllCustomarySummary();
        return ResponseEntity.ok().body(landApp);
    }

    //    @PostMapping(value = "/submit-statutory", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
//    @Operation(
//            summary = "Submit statutory land application with files",
//            description = "Unified endpoint to submit statutory application data and required documents in a single request."
//    )
//    public ResponseEntity<?> submitStatutory(
//            @RequestPart("data") StatutoryApplicationRequest request,
//            @RequestPart(value = "files", required = false) Map<String, MultipartFile> files
//    ) throws IOException {
//        Map<String, String> results = landApplicationService.submitStatutoryApplication(request, files);
//        return ResponseEntity.ok(Map.of("message", "Application submitted successfully", "uploads", results));
//    }


//    @PostMapping("/submit-statutory-data")
//    @Operation(
//            summary = "Create a new statutory application endpoint.",
//            description = "Creates a new statutory request in the system with the " +
//                    "provided information.This endpoint will return the ID of the request after a successful creation, pass the ID when user is uploading the files from the /upload-statutory-files endpoint"
//    )
//    public ResponseEntity<?> submitStatutoryForm(@RequestBody StatutoryApplicationRequest formRequest) {
//        Long formId = landApplicationService.saveStatutoryFormRequest(formRequest);
//        return ResponseEntity.ok(Map.of("formId", formId));
//    }
//
//    @PostMapping(value = "/upload-statutory-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
//    @Operation(
//            summary = "Upload files for statutory application",
//            description = "This endpoint is for user to upload required document " +
//                    "after filling and submitting their statutory application." +
//                    "Pass the formId returned from the submit-statutory-data response as formId in this request" +
//                    " and upload files"
//    )
//    public ResponseEntity<?> uploadStatutoryFiles(
//            @RequestParam("formId") Long formId,
//            @RequestPart(value = "passportPhoto", required = false) MultipartFile passportPhoto,
//            @RequestPart(value = "taxClearance", required = false) MultipartFile taxClearance,
//            @RequestPart(value = "feeReceipt", required = false) MultipartFile feeReceipt,
//            @RequestPart(value = "ageDeclaration", required = false) MultipartFile ageDeclaration,
//            @RequestPart(value = "naturalizationDoc", required = false) MultipartFile naturalizationDoc,
//            @RequestPart(value = "oathDeclaration", required = false) MultipartFile oathDeclaration
//    ) throws IOException {
//        landApplicationService.uploadFilesStatutory(formId, passportPhoto, taxClearance, feeReceipt, ageDeclaration, naturalizationDoc, oathDeclaration);
//        return ResponseEntity.ok("Files uploaded successfully");
//    }



//    @GetMapping("/all-statutory-allocations")
//    @Operation(
//            summary = "Get all created customary application from the database",
//            description = "This endpoint is for user to upload required document " +
//                    "after filling and submitting their customary application."
//
//    )
//    public ResponseEntity<AppResponse<List<StatutoryApplicationResponse>>> getAllAllocations() {
//        List<StatutoryApplicationResponse> allocations = landApplicationService.getAllStatutoryAllocations();
//        return ResponseEntity.ok().body(AppResponse.<List<StatutoryApplicationResponse>>builder()
//                .message(AppConstant.ApiResponseMessage.GET)
//                .status(HttpStatus.OK.value()).data(allocations).error("").build());
//    }


}
