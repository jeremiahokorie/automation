package com.automation.core.reporting.provider.impl;

import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.model.ReportTable;
import com.automation.core.reporting.provider.ReportProvider;
import com.automation.core.wardactivity.enums.ActivityStatus;
import com.automation.core.wardactivity.repository.ActivityReportRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class WardActivityReportProvider implements ReportProvider {
    private static final List<String> COLUMNS = List.of("Ward", "Title", "Category", "Date", "Status");

    private final ActivityReportRepository activityReportRepository;

    @Override
    public ReportSource getSource() {
        return ReportSource.WARD_ACTIVITY;
    }

    @Override
    public boolean isStaffOnly() {
        return true;
    }

    @Override
    public ReportTable fetch(ReportRequest request, Long ownerId, Pageable pageable) {
        return ReportTable.of("Ward Activities", COLUMNS, activityReportRepository.searchAll(null,
                        request.statusAs(ActivityStatus.class), null, request.getStartDate(), request.getEndDate(), pageable)
                .map(a -> new Object[]{a.getWard().getName(), a.getTitle(), a.getCategory(), a.getDate(), a.getStatus()}));
    }
}
