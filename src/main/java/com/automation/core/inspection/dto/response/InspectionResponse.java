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
    /** When the application reached its current stage; null on applications made before it was recorded. */
    private LocalDateTime stageEnteredAt;

    /** Approval levels of this submission; null when a single officer review applies. */
    private Integer approvalTotalLevels;
    /** The level waiting for a decision; null when there are no levels or they have ended. */
    private Integer approvalCurrentLevel;
    private String approvalCurrentLevelName;
    private String approvalCurrentRole;

    /** True when a global admin decided it by override. */
    private boolean overridden;
    private LocalDateTime overriddenAt;
    private String overriddenBy;
    private String overrideReason;

    /** What the inspection lists and the review return for an inspection. */
    public static InspectionResponse from(com.automation.core.inspection.model.Inspection inspection) {
        return InspectionResponse.builder()
                .id(inspection.getId())
                .applicantName(inspection.getApplicantName())
                .requestId(inspection.getRequestId())
                .applicationType(inspection.getApplicationType())
                .status(inspection.getStatus())
                .paymentStatus(inspection.getPaymentStatus())
                .trackingReference(inspection.getTrackingReference())
                .description(inspection.getDescription())
                .notes(inspection.getNotes())
                .sourceService(inspection.getSourceService())
                .createdAt(inspection.getCreatedAt())
                .updatedAt(inspection.getUpdatedAt())
                .assignedTo(inspection.getAssignedTo())
                .stageEnteredAt(inspection.getStageEnteredAt())
                .approvalTotalLevels(inspection.getApprovalTotalLevels())
                .approvalCurrentLevel(inspection.getApprovalCurrentLevel())
                .approvalCurrentLevelName(inspection.getApprovalCurrentLevelName())
                .approvalCurrentRole(inspection.getApprovalCurrentRole())
                .overridden(inspection.getOverriddenAt() != null)
                .overriddenAt(inspection.getOverriddenAt())
                .overriddenBy(inspection.getOverriddenBy())
                .overrideReason(inspection.getOverrideReason())
                .build();
    }
}
