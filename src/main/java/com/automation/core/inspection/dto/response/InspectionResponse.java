package com.automation.core.inspection.dto.response;

import com.automation.core.payment.enums.PaymentStatus;
import com.automation.util.enums.Status;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class InspectionResponse {
    private Long id;


    private UUID requestId;
    private String sourceService;
    private String applicantName;
    private String applicationType;
    private Status status;
    private PaymentStatus paymentStatus;
    private String trackingReference;
    /** What the applicant said they are applying for, on the current submission. */
    private String description;

    private String assignedTo;
    private String notes;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
