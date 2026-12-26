package com.automation.core.tracking.dto.response;

import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.tracking.enums.ActionType;
import lombok.*;
import java.time.LocalDateTime;
import com.automation.core.tracking.enums.ApplicationStatus;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrackingApplicationResponse {
    private String trackingReference;
    private String serviceName;
    private ApplicationStatus status;
    private String currentStage;
    private boolean actionRequired;
    private ActionType actionType;
    private PaymentStatus paymentStatus;
    private boolean permitAvailable;
    /** ACTIVE, SUSPENDED or REVOKED once approved; null before. */
    private PermitStatus permitStatus;
    private String permitStatusReason;
    /** What the applicant said they are applying for; null on applications that predate it. */
    private String description;
    private LocalDateTime updatedAt;
}
