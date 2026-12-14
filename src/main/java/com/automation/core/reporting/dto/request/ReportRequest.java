package com.automation.core.reporting.dto.request;

import com.automation.core.global.exception.ApiException;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.reporting.enums.ExportFormat;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.tracking.enums.ServiceType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportRequest {
    private ReportSource source;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;
    /** Inclusive. */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;
    /** Allowed values depend on the source. */
    private String status;
    /** APPLICATIONS and PAYMENTS only. */
    private ServiceType serviceType;
    /** APPLICATIONS only. */
    private PaymentStatus paymentStatus;
    private String mdaType;
    /** Ignored unless the caller can view all reports. */
    private Long userId;
    private ExportFormat format;

    public LocalDateTime startOrNull() {
        return startDate == null ? null : startDate.atStartOfDay();
    }

    /** Midnight after the end date, so the whole day is included. */
    public LocalDateTime endExclusiveOrNull() {
        return endDate == null ? null : endDate.plusDays(1).atStartOfDay();
    }

    public <E extends Enum<E>> E statusAs(Class<E> type) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown status '" + status + "'. Use one of "
                    + Arrays.toString(type.getEnumConstants()));
        }
    }
}
