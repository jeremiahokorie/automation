package com.automation.core.permit.dto.response;

import com.automation.core.permit.enums.PermitAction;

import java.time.LocalDateTime;

public record PermitHistoryResponse(PermitAction action, String reason, String by, LocalDateTime at) {
}
