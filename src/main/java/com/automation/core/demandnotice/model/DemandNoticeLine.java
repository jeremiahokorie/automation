package com.automation.core.demandnotice.model;

import com.automation.core.mda.model.mdaModel;
import com.automation.core.revenue.model.RevenueHead;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One liability on a notice: a revenue item of an MDA for a period, with the law that imposes it. */
@Entity
@Table(name = "demand_notice_line", indexes = {
        @Index(name = "idx_dn_line_notice", columnList = "notice_id"),
        @Index(name = "idx_dn_line_revenue_head", columnList = "revenue_head_id")})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandNoticeLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notice_id", nullable = false)
    private DemandNotice notice;

    @Column(name = "line_no", nullable = false)
    private int lineNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mda_id", nullable = false)
    private mdaModel mda;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "revenue_head_id", nullable = false)
    private RevenueHead revenueHead;

    // Names as printed on the notice
    @Column(name = "mda_name", nullable = false)
    private String mdaName;
    @Column(name = "revenue_head_name", nullable = false)
    private String revenueHeadName;
    @Column(name = "revenue_head_code", nullable = false)
    private String revenueHeadCode;

    @Column(length = 500)
    private String description;

    /** The law and section that impose the liability, as printed on the notice. */
    @Column(name = "legal_basis", nullable = false, length = 300)
    private String legalBasis;

    @Column(name = "period_from", nullable = false)
    private LocalDate periodFrom;
    @Column(name = "period_to", nullable = false)
    private LocalDate periodTo;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal principal;
    @Builder.Default
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal penalty = BigDecimal.ZERO;
    @Builder.Default
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal interest = BigDecimal.ZERO;

    /** Approved waivers (relief from penalty and interest). */
    @Builder.Default
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal waived = BigDecimal.ZERO;
    /** Approved concessions. */
    @Builder.Default
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal conceded = BigDecimal.ZERO;
    /** Payments applied to this line. */
    @Builder.Default
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal paid = BigDecimal.ZERO;

    public BigDecimal total() {
        return principal.add(penalty).add(interest);
    }

    public BigDecimal reduced() {
        return waived.add(conceded);
    }

    public BigDecimal balance() {
        return total().subtract(reduced()).subtract(paid);
    }

    /** What a waiver may still remove: unpaid penalty and interest. */
    public BigDecimal waivable() {
        return penalty.add(interest).subtract(waived).min(balance()).max(BigDecimal.ZERO);
    }
}
