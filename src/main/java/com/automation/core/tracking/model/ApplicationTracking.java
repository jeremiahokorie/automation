package com.automation.core.tracking.model;

import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.global.model.User;
import com.automation.core.tracking.enums.ActionType;
import com.automation.core.tracking.enums.ApplicationStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "application_tracking", indexes = {
    @Index(name = "idx_tracking_user", columnList = "user_id"),
    @Index(name = "idx_tracking_ref", columnList = "trackingReference")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApplicationTracking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String trackingReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String serviceId;

    @Column(nullable = false)
    private Long applicationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationStatus currentStatus;

    @Column(nullable = false)
    private String currentStage;

    @Builder.Default
    private boolean isActionRequired = false;

    private String actionMessage;

    @Enumerated(EnumType.STRING)
    private ActionType actionType;

    /** Null when the application does not require online payment. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private PaymentStatus paymentStatus;

    private String permitUrl;

    /** The applicant's description and acceptance of the declaration, for this submission. */
    @Embedded
    private ApplicationDeclaration declaration;

    /** Null until the application is approved; ACTIVE from then until a super admin suspends or revokes it. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "permit_status", length = 20)
    private PermitStatus permitStatus;

    @Column(name = "permit_status_reason", length = 500)
    private String permitStatusReason;

    @Column(name = "permit_status_changed_by")
    private String permitStatusChangedBy;

    @Column(name = "permit_status_changed_at")
    private LocalDateTime permitStatusChangedAt;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
