package com.automation.core.reporting.provider.impl;

import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.model.ReportTable;
import com.automation.core.reporting.provider.ReportProvider;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ApplicationsReportProvider implements ReportProvider {
    private static final List<String> COLUMNS = List.of("Reference", "Service", "Applicant", "Email", "Status", "Payment",
            "Amount Paid (NGN)", "Submitted", "Last Updated");
    private static final int SERVICE = 1;

    private final ApplicationTrackingRepository trackingRepository;

    @Override
    public ReportSource getSource() {
        return ReportSource.APPLICATIONS;
    }

    @Override
    public ReportTable fetch(ReportRequest request, Long ownerId, Pageable pageable) {
        String serviceId = request.getServiceType() == null ? null : request.getServiceType().name();
        Page<Object[]> page = trackingRepository.findReportRows(ownerId, serviceId,
                request.statusAs(ApplicationStatus.class), request.getPaymentStatus(),
                request.startOrNull(), request.endExclusiveOrNull(), pageable);
        page.forEach(row -> row[SERVICE] = ServiceType.labelOf((String) row[SERVICE]));
        return ReportTable.of("Applications", COLUMNS, page);
    }
}
