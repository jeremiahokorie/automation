package com.automation.core.reporting.provider.impl;

import com.automation.core.basepa.dto.response.EnvironmentResponse;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.basepa.repository.EnvironmentRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BasepaReportProvider implements ReportProvider {
    private final EnvironmentRepository environmentRepository;
    private final UserRepository userRepository;

    @Override
    public ReportResponse generateReport(ReportRequest request) {
        List<EnvironmentApplication> entities;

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
            entities = environmentRepository.findByCreatedByAndStatusAndCreatedAtBetween(user, status, start, end);
        } else if (user != null) {
            entities = environmentRepository.findByCreatedByAndCreatedAtBetween(user, start, end);
        } else if (status != null) {
            entities = environmentRepository.findByStatusAndCreatedAtBetween(status, start, end);
        } else {
            entities = environmentRepository.findByCreatedAtBetween(start, end);
        }

        byte[] content;
        String contentType;
        String fileName;

        switch (request.getFormat() != null ? request.getFormat() : ExportFormat.JSON) {
            case PDF -> {
                content = ReportUtil.generateGenericPdfReport(
                    "BASEPA Environmental Report",
                    "Basepa Authority General Report",
                    entities,
                    (e) -> new String[]{ "S/N", "Applicant Name", "Facility", "Status" },
                    (e, i) -> new String[]{ String.valueOf(i), e.getApplicantName(), e.getFacilityName(), String.valueOf(e.getStatus()) }
                );
                contentType = "application/pdf";
                fileName = "basepa_report.pdf";
            }
            case CSV -> {
                content = ReportUtil.generateGenericCsvReport(entities,
                    new String[]{"S/N", "Applicant Name", "Facility", "Status"},
                    e -> new String[]{e.getApplicantName(), e.getFacilityName(), String.valueOf(e.getStatus())});
                contentType = "text/csv";
                fileName = "basepa_report.csv";
            }
            case JSON -> {
                List<EnvironmentResponse> dtos = entities.stream()
                        .map(e -> EnvironmentResponse.builder()
                                .id(e.getId())
                                .applicantName(e.getApplicantName())
                                .contactPerson(e.getContactPerson())
                                .phone(e.getPhone())
                                .email(e.getEmail())
                                .address(e.getAddress())
                                .isPayed(e.getIsPayed())
                                .permitType(e.getPermitType())
                                .wasteDescription(e.getWasteDescription())
                                .wasteSource(e.getWasteSource() != null ? e.getWasteSource().toString() : null)
                                .wasteQuantity(e.getWasteQuantity())
                                .disposalFrequency(e.getDisposalFrequency())
                                .disposalMethod(e.getDisposalMethod())
                                .disposalLocation(e.getDisposalLocation())
                                .facilityName(e.getFacilityName())
                                .facilityAddress(e.getFacilityAddress())
                                .industryType(e.getIndustryType())
                                .operationalLicenseNumber(e.getOperationalLicenseNumber())
                                .hasEnvironmentalAudit(e.getHasEnvironmentalAudit())
                                .applicationDate(e.getApplicationDate())
                                .status(e.getStatus())
                                .authorizationUrl(e.getAuthorizationUrl())
                                .build())
                        .collect(Collectors.toList());
                content = ReportUtil.generateJsonReport(dtos);
                contentType = "application/json";
                fileName = "basepa_report.json";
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
        return ReportSource.BASEPA;
    }
}
