package com.automation.core.tracking.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.List;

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
    LANDS_STATUTORY("Statutory Land Allocation"),
    TRANSPORT_VEHICLE_LICENCE("Commercial Vehicle Licence"),
    TRANSPORT_VEHICLE_LICENCE_RENEWAL("Commercial Vehicle Licence Renewal"),
    /** Payment of a demand notice. Not an application: it has no fee, tracking record or permit. */
    DEMAND_NOTICE("Demand Notice");

    private final String label;

    /** The application services: everything but DEMAND_NOTICE. */
    public static List<ServiceType> applications() {
        return Arrays.stream(values()).filter(type -> type != DEMAND_NOTICE).toList();
    }

    public static boolean isKnown(String serviceId) {
        return Arrays.stream(values()).anyMatch(type -> type.name().equals(serviceId));
    }

    /** Falls back to the raw ID for services outside this flow, such as ABIA_ID. */
    public static String labelOf(String serviceId) {
        return isKnown(serviceId) ? valueOf(serviceId).label : serviceId;
    }
}
