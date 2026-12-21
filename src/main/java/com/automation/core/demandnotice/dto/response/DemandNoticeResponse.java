package com.automation.core.demandnotice.dto.response;

import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.enums.DemandNoticeType;
import com.automation.core.demandnotice.enums.EnforcementStage;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * One notice in full. actions: what the caller may do next (EDIT, SUBMIT, APPROVE, REJECT, ISSUE, RECORD_SERVICE,
 * REVISE, REQUEST_WAIVER, REQUEST_CONCESSION, REQUEST_CANCELLATION, RECORD_OBJECTION, SEND_REMINDER,
 * SEND_FINAL_NOTICE, AUTHORISE_ENFORCEMENT, PAY, OBJECT). The server still checks every action.
 * enforceableFrom: the first day enforcement steps are allowed, once served.
 * notes, createdBy and documentSha256 are left out of the payer's view.
 */
@Builder
public record DemandNoticeResponse(Long id, String noticeNumber, DemandNoticeType type, DemandNoticeStatus status,
                                   Long payerId, String payerName, String payerAddress, String payerEmail,
                                   String payerPhone, String payerAbsin, Long businessId, String businessName,
                                   int revisionNumber, NoticeRef revisionOf, String revisionReason,
                                   NoticeRef supersededBy, List<DemandNoticeLineResponse> lines, BigDecimal total,
                                   BigDecimal reduced, BigDecimal paid, BigDecimal balance, String currency,
                                   String notes, String createdBy, LocalDateTime createdAt, LocalDateTime submittedAt,
                                   String decidedBy, LocalDateTime decidedAt, String decisionNote, String issuedBy,
                                   LocalDateTime issuedAt, ServiceDetails service, LocalDate dueDate,
                                   LocalDate objectionDeadline, LocalDate enforceableFrom, boolean overdue,
                                   EnforcementStage enforcementStage, LocalDate finalNoticeDeadline,
                                   LocalDateTime closedAt, String closedReason, String documentSha256,
                                   List<AdjustmentResponse> adjustments, List<ObjectionResponse> objections,
                                   List<NoticePaymentResponse> payments, List<String> actions) {
}
