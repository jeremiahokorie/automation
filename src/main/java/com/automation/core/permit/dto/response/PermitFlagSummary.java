package com.automation.core.permit.dto.response;

import java.time.LocalDateTime;

public record PermitFlagSummary(String reason, String flaggedBy, LocalDateTime flaggedAt) {
}
