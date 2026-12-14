package com.automation.core.reporting.provider.impl;

import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.model.ReportTable;
import com.automation.core.reporting.provider.ReportProvider;
import com.automation.util.enums.Status;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CommerceReportProvider implements ReportProvider {
    private static final List<String> COLUMNS = List.of("Business Number", "Business Name", "Owner", "Phone", "Email",
            "Status", "Submitted", "Expires");

    private final BusinessRepository businessRepository;

    @Override
    public ReportSource getSource() {
        return ReportSource.COMMERCE;
    }

    @Override
    public ReportTable fetch(ReportRequest request, Long ownerId, Pageable pageable) {
        return ReportTable.of("Business Registrations", COLUMNS, businessRepository.findReportRows(ownerId,
                request.statusAs(Status.class), request.startOrNull(), request.endExclusiveOrNull(), pageable));
    }
}
