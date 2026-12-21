package com.automation.core.demandnotice.dto.response;

import java.math.BigDecimal;

/** outstanding = billed - reduced - paid. */
public record MdaTotals(Long mdaId, String mdaName, long notices, BigDecimal billed, BigDecimal reduced,
                        BigDecimal paid, BigDecimal outstanding) {
}
