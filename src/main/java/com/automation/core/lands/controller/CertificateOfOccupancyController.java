package com.automation.core.lands.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import com.automation.config.FinalApprovalDeniedHandler;
import com.automation.util.SecurityUtils;
import com.automation.core.basepa.dto.request.ApprovalRequest;
import com.automation.core.basepa.dto.response.ApprovalResponse;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.global.exception.GlobalException;
import com.automation.core.lands.dto.response.CertificateResponse;
import com.automation.core.lands.model.CertificateOfOccupancy;
import com.automation.core.lands.service.service.CertificateOfOccupancyService;
import com.automation.util.constant.AppConstant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/lands/certificate-of-occupancy")
@RequiredArgsConstructor
public class CertificateOfOccupancyController {

    @Autowired
    private CertificateOfOccupancyService certificateOfOccupancyService;

    @PostMapping("/upload")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'COO_W')")
    public ResponseEntity<Map<String, String>> uploadDocuments(@RequestParam String applicantName,String applicantEmail,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) Boolean declarationAccepted, @RequestParam Map<String, MultipartFile> documents) {
        try {
            Map<String, String> response = certificateOfOccupancyService.uploadDocuments(applicantName, description, declarationAccepted, documents);
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            e.printStackTrace();
            Map<String, String> errorResponse = new HashMap<>();
            errorResponse.put("error", "Failed to upload documents");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    @GetMapping("/all")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'COO_R')")
    public ResponseEntity<AppResponse<List<CertificateResponse>>> getAllAllocations() {
        List<CertificateResponse> applyCofO = certificateOfOccupancyService.getCofOs();
        return ResponseEntity.ok().body(AppResponse.<List<CertificateResponse>>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                .status(HttpStatus.OK.value()).data(applyCofO).error("").build());
    }


    @PutMapping("/{id}/approve")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = FinalApprovalDeniedHandler.class)
    public ResponseEntity<AppResponse<ApprovalResponse>> approvePermit(
            @PathVariable Long id,
            @Valid @RequestBody ApprovalRequest commentRequest) {

        ApprovalResponse approval = certificateOfOccupancyService.approveCofO(id, commentRequest);

        AppResponse<ApprovalResponse> response = AppResponse.<ApprovalResponse>builder()
                .message(AppConstant.ApiResponseMessage.UPDATE)
                .status(HttpStatus.OK.value())
                .data(approval)
                .error("")
                .build();
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'COO_A')")
    public ResponseEntity<AppResponse<ApprovalResponse>> rejectBusiness(
            @PathVariable Long id,
            @RequestBody ApprovalRequest commentRequest) {

        ApprovalResponse reject = certificateOfOccupancyService.rejectCofO(id, commentRequest);

        AppResponse<ApprovalResponse> response = AppResponse.<ApprovalResponse>builder()
                .message(AppConstant.ApiResponseMessage.UPDATE)
                .status(HttpStatus.OK.value())
                .data(reject)
                .error("")
                .build();

        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'COO_R')")
    public ResponseEntity<byte[]> downloadCertificate(@PathVariable Long id) {
        byte[] pdf = certificateOfOccupancyService.downloadCertificate(id);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("attachment", "CofO_" + id + ".pdf");

        return new ResponseEntity<>(pdf, headers, HttpStatus.OK);
    }
}
