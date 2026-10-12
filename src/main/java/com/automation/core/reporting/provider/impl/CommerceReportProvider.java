package com.automation.core.reporting.provider.impl;

import com.automation.core.commerce.dto.response.BusinessRegistrationResponse;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ExportFormat;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.model.ReportResponse;
import com.automation.core.reporting.provider.ReportProvider;
import com.automation.util.ReportUtil;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommerceReportProvider implements ReportProvider {
    private final BusinessRepository businessRepository;
    private final UserRepository userRepository;

    @Override
    public ReportResponse generateReport(ReportRequest request) {
        List<BusinessRegistration> entities;

        LocalDateTime start = request.getStartDate() != null ? request.getStartDate().atStartOfDay() : LocalDateTime.MIN;
        LocalDateTime end = request.getEndDate() != null ? request.getEndDate().atTime(23, 59, 59) : LocalDateTime.MAX;

        User user = null;
        if (request.getUserId() != null) {
            user = userRepository.findById(request.getUserId()).orElse(null);
        }

        Status status = null;
        if (request.getStatus() != null) {
            try {
                status = Status.valueOf(request.getStatus().toUpperCase());
            } catch (IllegalArgumentException e) {
                // Log error or handle invalid status
            }
        }

        if (user != null && status != null) {
            entities = businessRepository.findByCreatedByAndStatusAndCreatedAtBetween(user, status, start, end);
        } else if (user != null) {
            entities = businessRepository.findByCreatedByAndCreatedAtBetween(user, start, end);
        } else if (status != null) {
            entities = businessRepository.findByStatusAndCreatedAtBetween(status, start, end);
        } else {
            entities = businessRepository.findByCreatedAtBetween(start, end);
        }

        byte[] content;
        String contentType;
        String fileName;

        switch (request.getFormat() != null ? request.getFormat() : ExportFormat.JSON) {
            case PDF -> {
                content = ReportUtil.generatePdfReportFromBusiness(entities, "Commerce Business Report");
                contentType = "application/pdf";
                fileName = "commerce_report.pdf";
            }
            case CSV -> {
                content = ReportUtil.generateGenericCsvReport(entities,
                    new String[]{"S/N", "Business Name", "Email", "Status"},
                    b -> new String[]{b.getBusinessName(), b.getEmail(), String.valueOf(b.getStatus())});
                contentType = "text/csv";
                fileName = "commerce_report.csv";
            }
            case JSON -> {
                List<BusinessRegistrationResponse> dtos = entities.stream()
                        .map(b -> BusinessRegistrationResponse.builder()
                                .id(b.getId())
                                .businessName(b.getBusinessName())
                                .ownerName(b.getOwnerName())
                                .address(b.getAddress())
                                .phone(b.getPhone())
                                .email(b.getEmail())
                                .status(b.getStatus())
                                .dateRegistered(b.getDateRegistered())
                                .isRenewal(b.isRenewal())
                                .comment(b.getComment())
                                .businessNumber(b.getBusinessNumber())
                                .authorizationUrl(b.getAuthorizationUrl())
                                .isPayed(b.getIsPayed())
                                .build())
                        .collect(Collectors.toList());
                content = ReportUtil.generateJsonReport(dtos);
                contentType = "application/json";
                fileName = "commerce_report.json";
            }
            default -> throw new IllegalArgumentException("Unsupported format: " + request.getFormat());
        }

        return ReportResponse.builder()
                .fileName(fileName)
                .contentType(contentType)
                .content(content)
                .size(content.length)
                .generatedAt(LocalDateTime.now())
                .build();
    }

    @Override
    public ReportSource getSource() {
        return ReportSource.COMMERCE;
    }
}
