package com.automation.core.reporting.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.dto.response.ReportPreviewResponse;
import com.automation.core.reporting.enums.ExportFormat;
import com.automation.core.reporting.model.ReportResponse;
import com.automation.core.reporting.model.ReportTable;
import com.automation.core.reporting.provider.ReportProvider;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Applicants only ever see their own records; staff who can view all reports see everyone's. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CentralReportingService {

    static final int MAX_EXPORT_ROWS = 10_000;
    private static final int MAX_PAGE_SIZE = 100;

    private final ReportingDispatcher reportingDispatcher;
    private final ReportRenderer reportRenderer;
    private final UserRepository userRepository;

    public ReportPreviewResponse preview(ReportRequest request, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        ReportTable table = fetch(request, pageable);
        int totalPages = (int) Math.ceil((double) table.totalRecords() / pageable.getPageSize());
        return new ReportPreviewResponse(table.title(), table.columns(), table.rows(), table.totals(),
                pageable.getPageNumber(), pageable.getPageSize(), table.totalRecords(), totalPages);
    }

    public ReportResponse export(ReportRequest request) {
        ReportTable table = fetch(request, PageRequest.of(0, MAX_EXPORT_ROWS));
        if (table.totalRecords() > MAX_EXPORT_ROWS) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "This report has " + table.totalRecords()
                    + " records and the limit is " + MAX_EXPORT_ROWS + ". Choose a shorter date range");
        }
        ExportFormat format = request.getFormat() == null ? ExportFormat.JSON : request.getFormat();
        byte[] content = reportRenderer.render(table, format);
        return ReportResponse.builder()
                .fileName(request.getSource().name().toLowerCase() + "_report_" + LocalDate.now() + "." + format.getExtension())
                .contentType(format.getContentType())
                .content(content)
                .size(content.length)
                .generatedAt(LocalDateTime.now())
                .build();
    }

    private ReportTable fetch(ReportRequest request, Pageable pageable) {
        if (request.getStartDate() != null && request.getEndDate() != null
                && request.getStartDate().isAfter(request.getEndDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The start date must not be after the end date");
        }
        ReportProvider provider = reportingDispatcher.getProvider(request.getSource());
        if (SecurityUtils.canViewAllReports()) {
            return provider.fetch(request, request.getUserId(), pageable);
        }
        if (provider.isStaffOnly()) {
            throw new AccessDeniedException("You do not have access to this report");
        }
        User user = userRepository.findByEmail(SecurityUtils.getCurrentUserEmail())
                .orElseThrow(() -> new AccessDeniedException("Sign in to view reports"));
        return provider.fetch(request, user.getId(), pageable);
    }
}
