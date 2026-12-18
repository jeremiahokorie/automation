package com.automation.core.permit.dto.response;

import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.tracking.enums.ServiceType;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * An issued permit or licence. {@code latestFlag} is the newest open flag, or null. {@code history} is only
 * filled for a single permit, newest first, and left out of lists.
 */
public record PermitRecord(
        String trackingReference,
        ServiceType serviceType,
        String serviceName,
        String holderName,
        String applicantEmail,
        LocalDateTime issuedAt,
        PermitStatus status,
        String statusReason,
        String statusChangedBy,
        LocalDateTime statusChangedAt,
        int flagCount,
        PermitFlagSummary latestFlag,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<PermitHistoryResponse> history) {

    public PermitRecord withHistory(List<PermitHistoryResponse> entries) {
        return new PermitRecord(trackingReference, serviceType, serviceName, holderName, applicantEmail, issuedAt, status,
                statusReason, statusChangedBy, statusChangedAt, flagCount, latestFlag, entries);
    }
}
