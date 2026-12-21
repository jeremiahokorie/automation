package com.automation.core.demandnotice.dto.response;

import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.enums.DemandNoticeType;
import com.automation.core.demandnotice.enums.EnforcementStage;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** One row of a list. overdue: served, still owed, and past its due date. */
public record DemandNoticeSummary(Long id, String noticeNumber, DemandNoticeType type, DemandNoticeStatus status,
                                  int revisionNumber, String payerName, String payerEmail, List<String> mdaNames,
                                  BigDecimal total, BigDecimal reduced, BigDecimal paid, BigDecimal balance,
                                  String currency, LocalDateTime createdAt, LocalDateTime issuedAt,
                                  LocalDateTime servedAt, LocalDate dueDate, boolean overdue,
                                  EnforcementStage enforcementStage) {
}
