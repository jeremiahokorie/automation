package com.automation.core.reporting.provider.impl;

import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.model.ReportTable;
import com.automation.core.reporting.provider.ReportProvider;
import com.automation.core.tracking.enums.ServiceType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PaymentsReportProvider implements ReportProvider {
    private static final List<String> COLUMNS = List.of("Payment Reference", "Application", "Service", "Applicant", "Email",
            "Amount (NGN)", "Status", "Channel", "Started", "Paid");
    private static final int SERVICE = 2;

    private final PaymentRepository paymentRepository;

    @Override
    public ReportSource getSource() {
        return ReportSource.PAYMENTS;
    }

    @Override
    public ReportTable fetch(ReportRequest request, Long ownerId, Pageable pageable) {
        TransactionStatus status = request.statusAs(TransactionStatus.class);
        LocalDateTime start = request.startOrNull();
        LocalDateTime end = request.endExclusiveOrNull();
        Page<Object[]> page = paymentRepository.findReportRows(ownerId, request.getServiceType(), status, start, end, pageable);
        page.forEach(row -> row[SERVICE] = ((ServiceType) row[SERVICE]).getLabel());
        return ReportTable.of("Payments", COLUMNS, page).withTotals(Map.of("Total received (NGN)",
                paymentRepository.sumReceived(ownerId, request.getServiceType(), status, start, end)));
    }
}
