package com.automation.core.demandnotice.model;

import com.automation.core.demandnotice.enums.PaymentSource;
import com.automation.core.payment.model.Payment;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Money applied to a notice. One row per Paystack payment, and one for what a revised notice carried over. */
@Entity
@Table(name = "demand_notice_payment", uniqueConstraints = @UniqueConstraint(name = "uk_dn_payment_payment", columnNames = "payment_id"),
        indexes = @Index(name = "idx_dn_payment_notice", columnList = "notice_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandNoticePayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notice_id", nullable = false)
    private DemandNotice notice;

    /** The Paystack transaction; null when carried forward. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id")
    private Payment payment;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private PaymentSource source;

    @Column(nullable = false, length = 100)
    private String reference;

    /** Applied to the notice. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    /** Received beyond what was owed: due for refund. */
    @Builder.Default
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal excess = BigDecimal.ZERO;

    @Column(name = "received_at", nullable = false)
    private LocalDateTime receivedAt;
}
