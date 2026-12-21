package com.automation.core.demandnotice.model;

import com.automation.core.demandnotice.enums.DemandNoticeAction;
import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** Audit trail of a notice: every action, who took it and when. Rows are only ever added. */
@Entity
@Table(name = "demand_notice_event", indexes = @Index(name = "idx_dn_event_notice", columnList = "notice_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandNoticeEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notice_id", nullable = false)
    private DemandNotice notice;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private DemandNoticeAction action;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "from_status", length = 20)
    private DemandNoticeStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "to_status", length = 20)
    private DemandNoticeStatus toStatus;

    @Column(length = 1000)
    private String details;

    @Column(name = "performed_by_id")
    private Long performedById;
    @Column(name = "performed_by")
    private String performedBy;
    @Column(name = "performed_at", nullable = false)
    private LocalDateTime performedAt;
}
