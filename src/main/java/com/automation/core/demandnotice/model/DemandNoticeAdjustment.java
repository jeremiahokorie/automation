package com.automation.core.demandnotice.model;

import com.automation.core.demandnotice.enums.AdjustmentType;
import com.automation.core.demandnotice.enums.DecisionStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A waiver, concession or cancellation requested by staff and decided by a super admin. */
@Entity
@Table(name = "demand_notice_adjustment", indexes = @Index(name = "idx_dn_adjustment_notice", columnList = "notice_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandNoticeAdjustment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notice_id", nullable = false)
    private DemandNotice notice;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private AdjustmentType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DecisionStatus status;

    /** Null for a cancellation. */
    @Column(precision = 19, scale = 2)
    private BigDecimal amount;

    /** Line it applies to; null spreads it over the lines in order. */
    @Column(name = "line_no")
    private Integer lineNo;

    @Column(nullable = false, length = 500)
    private String reason;

    /** The law or approval that allows the relief. Required for waivers and concessions. */
    @Column(name = "legal_basis", length = 300)
    private String legalBasis;

    @Column(name = "requested_by_id")
    private Long requestedById;
    @Column(name = "requested_by_name")
    private String requestedByName;
    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_by_name")
    private String decidedByName;
    @Column(name = "decided_at")
    private LocalDateTime decidedAt;
    @Column(name = "decision_note", length = 500)
    private String decisionNote;
}
