package com.automation.core.reporting.controller;

import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.dto.response.ReportPreviewResponse;
import com.automation.core.reporting.model.ReportResponse;
import com.automation.core.reporting.service.CentralReportingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reporting")
@RequiredArgsConstructor
@Tag(name = "Reports", description = "Applicants get their own records; staff with report access get everyone's")
public class CentralReportingController {
    private final CentralReportingService reportingService;

    @Operation(summary = "View a report on screen, one page at a time")
    @GetMapping("/preview")
    public ResponseEntity<AppResponse<ReportPreviewResponse>> previewReport(
            ReportRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), reportingService.preview(request, page, size)));
    }

    @Operation(summary = "Download a report as a file (PDF, EXCEL, CSV or JSON)")
    @GetMapping("/download")
    public ResponseEntity<byte[]> downloadReport(ReportRequest request) {
        ReportResponse report = reportingService.export(request);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(report.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(report.getFileName()).build().toString())
                .body(report.getContent());
    }

    @Operation(summary = "Get a report file as base64 inside a JSON response",
            description = "Kept for existing screens. Use /preview and /download for new ones.")
    @GetMapping("/spool")
    public ResponseEntity<AppResponse<ReportResponse>> spoolReport(ReportRequest request) {
        return ResponseEntity.ok(AppResponse.<ReportResponse>builder()
                .message("Report generated successfully")
                .status(HttpStatus.OK.value())
                .data(reportingService.export(request))
                .build());
    }
}
