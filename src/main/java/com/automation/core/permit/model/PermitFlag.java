package com.automation.core.permit.model;

import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.tracking.model.ApplicationTracking;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** An officer's concern about an issued permit. Open while it is neither dismissed nor resolved. */
@Entity
@Table(name = "permit_flags", indexes = @Index(name = "idx_permit_flags_tracking", columnList = "tracking_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PermitFlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tracking_id", nullable = false)
    private ApplicationTracking tracking;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "flagged_by_id")
    private Long flaggedById;

    @Column(name = "flagged_by_name")
    private String flaggedByName;

    @Column(name = "flagged_at", nullable = false)
    private LocalDateTime flaggedAt;

    @Column(name = "dismissed_at")
    private LocalDateTime dismissedAt;

    @Column(name = "dismissed_by")
    private String dismissedBy;

    @Column(name = "dismiss_reason", length = 500)
    private String dismissReason;

    /** SUSPENDED or REVOKED when the flag was closed by that action. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "resolved_by_action", length = 20)
    private PermitStatus resolvedByAction;

    public boolean isOpen() {
        return dismissedAt == null && resolvedByAction == null;
    }
}
