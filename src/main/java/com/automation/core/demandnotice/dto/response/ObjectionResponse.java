package com.automation.core.demandnotice.dto.response;

import com.automation.core.demandnotice.enums.ObjectionStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ObjectionResponse(Long id, Long noticeId, String noticeNumber, String payerName, ObjectionStatus status,
                                String grounds, LocalDate receivedOn, boolean filedByPayer, String recordedBy,
                                LocalDateTime recordedAt, String decidedBy, LocalDateTime decidedAt,
                                String decisionNote) {
}
