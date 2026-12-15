package com.automation.core.reporting.dto.request;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Report days are Nigerian days, whatever zone the server saves timestamps in. */
class ReportRequestTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 15);
    private final ReportRequest request = ReportRequest.builder().startDate(DAY).endDate(DAY).build();

    @Test
    void onAUtcServerTheDayStartsAnHourEarlier() {
        assertEquals(LocalDateTime.of(2026, 12, 14, 23, 0), request.startOrNull(ZoneOffset.UTC));
        assertEquals(LocalDateTime.of(2026, 12, 15, 23, 0), request.endExclusiveOrNull(ZoneOffset.UTC));
    }

    @Test
    void onALagosServerTheDayIsMidnightToMidnight() {
        ZoneId lagos = ZoneId.of("Africa/Lagos");
        assertEquals(LocalDateTime.of(2026, 12, 15, 0, 0), request.startOrNull(lagos));
        assertEquals(LocalDateTime.of(2026, 12, 16, 0, 0), request.endExclusiveOrNull(lagos));
    }

    @Test
    void aMonthOnAUtcServerStartsAt2300OnTheLastDayOfThePreviousMonth() {
        ReportRequest month = ReportRequest.builder().startDate(DAY.withDayOfMonth(1)).endDate(DAY).build();
        assertEquals(LocalDateTime.of(2026, 11, 30, 23, 0), month.startOrNull(ZoneOffset.UTC));
    }

    @Test
    void noDatesMeansNoBounds() {
        ReportRequest all = new ReportRequest();
        assertNull(all.startOrNull());
        assertNull(all.endExclusiveOrNull());
    }
}
