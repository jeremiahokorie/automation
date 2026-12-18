package com.automation.core.permit.dto.request;

/** @param status ACTIVE (reinstate), SUSPENDED or REVOKED */
public record PermitStatusRequest(String status, String reason) {
}
