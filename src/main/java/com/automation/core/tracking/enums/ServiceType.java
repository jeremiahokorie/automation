package com.automation.core.tracking.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * Applications that go through payment, inspection and approval.
 * The constant name is both the tracking serviceId and the revenueHeadCode that holds the fee.
 */
@Getter
@RequiredArgsConstructor
public enum ServiceType {
    COMMERCE_BUSINESS("Business Registration"),
    COMMERCE_BUSINESS_RENEWAL("Business Registration Renewal"),
    BASEPA_ENV("Environmental Permit"),
    BASEPA_ENV_RENEWAL("Environmental Permit Renewal"),
    SCHOOL_REG("School Registration"),
    LESSON_CENTRE_REG("Lesson Centre Registration"),
    HEALTH_FACILITY_REG("Health Facility Registration"),
    RESEARCH_ETHICS("Research Ethical Approval"),
    LANDS_CUSTOMARY("Customary Land Allocation"),
    LANDS_STATUTORY("Statutory Land Allocation");

    private final String label;

    public static boolean isKnown(String serviceId) {
        return Arrays.stream(values()).anyMatch(type -> type.name().equals(serviceId));
    }

    /** Falls back to the raw ID for services outside this flow, such as ABIA_ID. */
    public static String labelOf(String serviceId) {
        return isKnown(serviceId) ? valueOf(serviceId).label : serviceId;
    }
}
