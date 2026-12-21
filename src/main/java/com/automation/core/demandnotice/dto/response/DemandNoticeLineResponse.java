package com.automation.core.demandnotice.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DemandNoticeLineResponse(int lineNo, Long mdaId, String mdaName, Long revenueHeadId, String revenueHeadCode,
                                       String revenueHeadName, String description, String legalBasis,
                                       LocalDate periodFrom, LocalDate periodTo, BigDecimal principal, BigDecimal penalty,
                                       BigDecimal interest, BigDecimal total, BigDecimal waived, BigDecimal conceded,
                                       BigDecimal paid, BigDecimal balance) {
}
