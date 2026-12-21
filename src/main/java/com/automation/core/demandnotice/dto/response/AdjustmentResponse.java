package com.automation.core.demandnotice.dto.response;

import com.automation.core.demandnotice.enums.AdjustmentType;
import com.automation.core.demandnotice.enums.DecisionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AdjustmentResponse(Long id, Long noticeId, String noticeNumber, String payerName, AdjustmentType type,
                                 DecisionStatus status, BigDecimal amount, Integer lineNo, String reason,
                                 String legalBasis, String requestedBy, LocalDateTime requestedAt, String decidedBy,
                                 LocalDateTime decidedAt, String decisionNote) {
}
