package com.automation.core.reporting.provider;

import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.model.ReportTable;
import org.springframework.data.domain.Pageable;

public interface ReportProvider {

    ReportSource getSource();

    /** @param ownerId limits the report to this user's own records; null means everyone's */
    ReportTable fetch(ReportRequest request, Long ownerId, Pageable pageable);

    /** True if the data does not belong to individual applicants. */
    default boolean isStaffOnly() {
        return false;
    }
}
