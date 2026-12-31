package com.automation.core.payment.repository;

import com.automation.core.tracking.enums.ServiceType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.automation.core.global.model.User;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByReference(String reference);

    /** Locks the row so the webhook and the citizen's callback cannot settle it at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.reference = :reference")
    Optional<Payment> findForUpdate(String reference);

    Optional<Payment> findFirstByTrackingReferenceAndStatusOrderByIdDesc(String trackingReference, TransactionStatus status);

    List<Payment> findByTrackingReferenceAndStatusOrderByIdDesc(String trackingReference, TransactionStatus status);

    Optional<Payment> findFirstByTrackingReferenceOrderByIdDesc(String trackingReference);

    /** Oldest first, so a backlog is worked through in order. */
    List<Payment> findTop100ByStatusAndCreatedAtAfterOrderByIdAsc(TransactionStatus status, LocalDateTime createdAfter);

    Page<Payment> findByUser(User user, Pageable pageable);

    /**
     * Columns match PaymentsReportProvider. A null filter is ignored. Dates filter on when the money arrived
     * ({@code paidAt}), falling back to when the payment was started for payments that were never paid.
     */
    @Query("""
            SELECT p.reference, p.trackingReference, p.serviceType, CONCAT(u.firstName, ' ', u.lastName), u.email,
                   p.amount, p.status, p.channel, p.createdAt, p.paidAt
            FROM Payment p JOIN p.user u
            WHERE (:ownerId IS NULL OR p.user.id = :ownerId)
              AND (:serviceType IS NULL OR p.serviceType = :serviceType)
              AND (:status IS NULL OR p.status = :status)
              AND (CAST(:start AS LocalDateTime) IS NULL OR COALESCE(p.paidAt, p.createdAt) >= :start)
              AND (CAST(:end AS LocalDateTime) IS NULL OR COALESCE(p.paidAt, p.createdAt) < :end)
            ORDER BY p.id DESC
            """)
    Page<Object[]> findReportRows(Long ownerId, ServiceType serviceType, TransactionStatus status,
                                  LocalDateTime start, LocalDateTime end, Pageable pageable);

    /** Total received for the same filters as {@link #findReportRows}. */
    @Query("""
            SELECT COALESCE(SUM(p.amount), 0) FROM Payment p
            WHERE (:ownerId IS NULL OR p.user.id = :ownerId)
              AND (:serviceType IS NULL OR p.serviceType = :serviceType)
              AND (:status IS NULL OR p.status = :status)
              AND (CAST(:start AS LocalDateTime) IS NULL OR COALESCE(p.paidAt, p.createdAt) >= :start)
              AND (CAST(:end AS LocalDateTime) IS NULL OR COALESCE(p.paidAt, p.createdAt) < :end)
              AND p.status = SUCCESS
            """)
    BigDecimal sumReceived(Long ownerId, ServiceType serviceType, TransactionStatus status, LocalDateTime start, LocalDateTime end);
}
