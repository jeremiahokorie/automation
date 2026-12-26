package com.automation.core.transport.dto.response;

/** Counts of the caller's licences, or everyone's for staff who see all applications. */
public record VehicleLicenceSummaryResponse(long total, long pending, long reviewed, long approved, long rejected) {
}
