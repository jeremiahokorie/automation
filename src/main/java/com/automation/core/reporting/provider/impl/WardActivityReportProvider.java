package com.automation.core.reporting.provider.impl;

import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.model.ReportTable;
import com.automation.core.reporting.provider.ReportProvider;
import com.automation.core.wardactivity.enums.ActivityStatus;
import com.automation.core.wardactivity.repository.ActivityReportRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
        // Sorted here, not in the query: GET /reports shares searchAll and sends its own sort
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "id"));
        return ReportTable.of("Ward Activities", COLUMNS, activityReportRepository.searchAll(null,
                        request.statusAs(ActivityStatus.class), null, request.getStartDate(), request.getEndDate(), newestFirst)
                .map(a -> new Object[]{a.getWard().getName(), a.getTitle(), a.getCategory(), a.getDate(), a.getStatus()}));
    }
}
