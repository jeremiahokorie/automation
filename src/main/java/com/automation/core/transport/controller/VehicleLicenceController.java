package com.automation.core.transport.controller;

import com.automation.config.FinalApprovalDeniedHandler;
import com.automation.core.basepa.dto.request.ApprovalRequest;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.transport.dto.request.VehicleLicenceRenewalRequest;
import com.automation.core.transport.dto.request.VehicleLicenceRequest;
import com.automation.core.transport.dto.response.VehicleLicenceResponse;
import com.automation.core.transport.dto.response.VehicleLicenceSummaryResponse;
import com.automation.core.transport.service.VehicleLicenceService;
import com.automation.util.SecurityUtils;
import com.automation.util.constant.AppConstant;
import com.automation.util.enums.Status;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * Ministry of Transportation: commercial vehicle licences. TRN_W applies and renews, TRN_R views (citizens only their
 * own), TRN_A rejects; officers review through PUT /{id}/review or /inspection, and only super admins approve.
 */
@RestController
@RequestMapping("/api/transport/vehicle-licence")
@RequiredArgsConstructor
public class VehicleLicenceController {

    private static final String DOCUMENTS = "Send the form as a JSON part named data, and each document (PDF, JPG or "
            + "PNG, 1 MB or smaller) as a part named vehicleRegistration, proofOfOwnership, insuranceCertificate, "
            + "roadworthinessCertificate, ownerIdentification, passportPhoto or unionMembership.";

    private final VehicleLicenceService service;

    @PostMapping(value = "/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'TRN_W')")
    @Operation(summary = "Apply for a commercial vehicle licence", description = DOCUMENTS
            + " All but unionMembership are required.")
    public ResponseEntity<AppResponse<VehicleLicenceResponse>> apply(
            @RequestPart("data") VehicleLicenceRequest request,
            // Every file part, keyed by its name (@RequestPart cannot bind a Map)
            @RequestParam Map<String, MultipartFile> files) {
        return ok(service.apply(request, files), AppConstant.ApiResponseMessage.CREATED);
    }

    @PostMapping(value = "/{id}/renew", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'TRN_W')")
    @Operation(summary = "Renew an approved commercial vehicle licence", description = DOCUMENTS
            + " A renewal must send a new insuranceCertificate and roadworthinessCertificate; the others replace the "
            + "stored ones when sent.")
    public ResponseEntity<AppResponse<VehicleLicenceResponse>> renew(
            @PathVariable Long id,
            @RequestPart("data") VehicleLicenceRenewalRequest request,
            @RequestParam Map<String, MultipartFile> files) {
        return ok(service.renew(id, request, files), AppConstant.ApiResponseMessage.UPDATE);
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'TRN_R')")
    @Operation(summary = "List commercial vehicle licences", description = "Everyone's for staff who see all applications, otherwise the caller's own")
    public ResponseEntity<AppResponse<Page<VehicleLicenceResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(required = false) Status status) {
        return ok(service.list(page, size, sortBy, sortDir, status), AppConstant.ApiResponseMessage.GET);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'TRN_R')")
    public ResponseEntity<AppResponse<VehicleLicenceSummaryResponse>> summary() {
        return ok(service.summary(), AppConstant.ApiResponseMessage.GET);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'TRN_R')")
    public ResponseEntity<AppResponse<VehicleLicenceResponse>> get(@PathVariable Long id) {
        return ok(service.get(id), AppConstant.ApiResponseMessage.GET);
    }

    @GetMapping("/{id}/documents/{documentId}")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'TRN_R')")
    @Operation(summary = "Open a document of a licence", description = "For its applicant and for staff who see all applications")
    public ResponseEntity<byte[]> document(@PathVariable Long id, @PathVariable String documentId) {
        return service.document(id, documentId).inline(documentId);
    }

    @GetMapping("/{id}/licence")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'TRN_R')")
    @Operation(summary = "Download the issued licence", description = "The newest approved licence or renewal, with the permit registry's rules")
    public ResponseEntity<Resource> licence(@PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"vehicle-licence.pdf\"")
                .body(service.licence(id));
    }

    @PutMapping("/{id}/review")
    @PreAuthorize(SecurityUtils.IS_OFFICER)
    @Operation(summary = "Mark a paid application as reviewed by an officer")
    public ResponseEntity<AppResponse<Void>> review(@PathVariable Long id, @RequestBody(required = false) ApprovalRequest request) {
        service.review(id, request == null ? null : request.getComment());
        return ok(null, AppConstant.ApiResponseMessage.UPDATE);
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = FinalApprovalDeniedHandler.class)
    public ResponseEntity<AppResponse<Void>> approve(@PathVariable Long id, @RequestBody(required = false) ApprovalRequest request) {
        service.approve(id, request == null ? null : request.getComment());
        return ok(null, AppConstant.ApiResponseMessage.UPDATE);
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'TRN_A')")
    public ResponseEntity<AppResponse<Void>> reject(@PathVariable Long id, @RequestBody(required = false) ApprovalRequest request) {
        service.reject(id, request == null ? null : request.getComment());
        return ok(null, AppConstant.ApiResponseMessage.UPDATE);
    }

    private static <T> ResponseEntity<AppResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(AppResponse.<T>builder().message(message).status(HttpStatus.OK.value()).data(data).error("").build());
    }
}
