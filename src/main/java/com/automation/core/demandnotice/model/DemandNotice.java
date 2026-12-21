package com.automation.core.demandnotice.model;

import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.enums.DemandNoticeType;
import com.automation.core.demandnotice.enums.EnforcementStage;
import com.automation.core.demandnotice.enums.ServiceMethod;
import com.automation.core.global.model.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A demand notice: a bill for one or more liabilities of a payer. A CONSOLIDATED notice (CDN) bundles liabilities of
 * several MDAs or revenue items. Everything printed on the notice (payer details, MDA and revenue item names) is
 * copied when the draft is saved, so later changes elsewhere never alter a notice that has been issued. An issued
 * notice is never edited: corrections are revisions, which replace it once issued.
 */
@Entity
@Table(name = "demand_notice", indexes = {
        @Index(name = "idx_demand_notice_payer", columnList = "payer_id"),
        @Index(name = "idx_demand_notice_status", columnList = "status")})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandNotice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Assigned when issued: DN-2026-000001, CDN-2026-000001, and -R1, -R2 for revisions. */
    @Column(name = "notice_number", unique = true, length = 40)
    private String noticeNumber;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DemandNoticeType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DemandNoticeStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payer_id", nullable = false)
    private User payer;

    /** Set when the notice is addressed to one of the payer's registered businesses. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "business_id")
    private BusinessRegistration business;

    @Column(name = "payer_name", nullable = false)
    private String payerName;

    @Column(name = "payer_address", nullable = false, length = 500)
    private String payerAddress;

    @Column(name = "payer_email")
    private String payerEmail;

    @Column(name = "payer_phone", length = 50)
    private String payerPhone;

    /** Abia State Identification Number, when the payer has one. */
    @Column(name = "payer_absin", length = 50)
    private String payerAbsin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revision_of_id")
    private DemandNotice revisionOf;

    @Builder.Default
    @Column(name = "revision_number", nullable = false)
    private int revisionNumber = 0;

    @Column(name = "revision_reason", length = 500)
    private String revisionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "superseded_by_id")
    private DemandNotice supersededBy;

    @Builder.Default
    @OneToMany(mappedBy = "notice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo ASC")
    private List<DemandNoticeLine> lines = new ArrayList<>();

    @Builder.Default
    @Column(nullable = false, length = 3)
    private String currency = "NGN";

    /** Internal note for staff; not printed. */
    @Column(length = 1000)
    private String notes;

    // --- who did what, kept on the notice as well as in its history ---

    @Column(name = "created_by_id")
    private Long createdById;
    @Column(name = "created_by_name")
    private String createdByName;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "submitted_by_id")
    private Long submittedById;
    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "decided_by_name")
    private String decidedByName;
    @Column(name = "decided_at")
    private LocalDateTime decidedAt;
    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "issued_by_name")
    private String issuedByName;
    @Column(name = "issued_at")
    private LocalDateTime issuedAt;

    // --- service on the payer: the payment and objection periods run from it ---

    @Column(name = "served_at")
    private LocalDateTime servedAt;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "service_method", length = 20)
    private ServiceMethod serviceMethod;
    @Column(name = "served_to")
    private String servedTo;
    @Column(name = "served_by")
    private String servedBy;
    @Column(name = "service_proof", length = 500)
    private String serviceProof;
    @Column(name = "service_recorded_by")
    private String serviceRecordedBy;

    @Column(name = "due_date")
    private LocalDate dueDate;
    @Column(name = "objection_deadline")
    private LocalDate objectionDeadline;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "enforcement_stage", length = 20)
    private EnforcementStage enforcementStage;
    @Column(name = "final_notice_deadline")
    private LocalDate finalNoticeDeadline;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;
    @Column(name = "closed_reason", length = 500)
    private String closedReason;

    @Version
    private Long version;

    // --- amounts, all derived from the lines ---

    public BigDecimal total() {
        return sum(DemandNoticeLine::total);
    }

    public BigDecimal paid() {
        return sum(DemandNoticeLine::getPaid);
    }

    public BigDecimal reduced() {
        return sum(DemandNoticeLine::reduced);
    }

    public BigDecimal balance() {
        return sum(DemandNoticeLine::balance);
    }

    private BigDecimal sum(java.util.function.Function<DemandNoticeLine, BigDecimal> amount) {
        return lines.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** DN-2026-000001-R2 → DN-2026-000001 */
    public static String rootNumber(String number) {
        return number == null ? null : number.replaceFirst("-R\\d+$", "");
    }
}
