package com.automation.core.inspection.dto.response;

/** The person who applied. Any field may be null. */
public record ReviewApplicant(String name, String email, String phone) {
}
