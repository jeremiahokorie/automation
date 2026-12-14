package com.automation.core.payment.repository;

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

import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByReference(String reference);

    /** Locks the row so the webhook and the citizen's callback cannot settle it at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.reference = :reference")
    Optional<Payment> findForUpdate(String reference);

    Optional<Payment> findFirstByTrackingReferenceAndStatusOrderByIdDesc(String trackingReference, TransactionStatus status);

    Page<Payment> findByUser(User user, Pageable pageable);
}
