package com.automation.core.demandnotice.model;

import com.automation.core.demandnotice.enums.ObjectionStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** The payer's written objection to a notice. While it is pending, or once upheld, the notice cannot be enforced. */
@Entity
@Table(name = "demand_notice_objection", indexes = @Index(name = "idx_dn_objection_notice", columnList = "notice_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandNoticeObjection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notice_id", nullable = false)
    private DemandNotice notice;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ObjectionStatus status;

    @Column(nullable = false, length = 2000)
    private String grounds;

    /** The day the objection reached the government, which decides whether it was in time. */
    @Column(name = "received_on", nullable = false)
    private LocalDate receivedOn;

    /** True when the payer filed it on the portal; false when staff recorded a written objection. */
    @Column(name = "filed_by_payer", nullable = false)
    private boolean filedByPayer;

    @Column(name = "recorded_by_name")
    private String recordedByName;
    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    @Column(name = "decided_by_name")
    private String decidedByName;
    @Column(name = "decided_at")
    private LocalDateTime decidedAt;
    @Column(name = "decision_note", length = 1000)
    private String decisionNote;
}
